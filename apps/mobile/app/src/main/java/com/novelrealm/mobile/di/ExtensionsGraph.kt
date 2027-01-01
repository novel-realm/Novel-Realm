package com.novelrealm.mobile.di

import android.content.Context
import android.util.Log
import com.novelrealm.mobile.BuildConfig
import com.novelrealm.mobile.core.data.chaptercache.CacheFolders
import com.novelrealm.mobile.core.data.chaptercache.ChapterCache
import com.novelrealm.mobile.core.data.download.manager.Downloads
import com.novelrealm.mobile.core.data.extension.manager.ExtensionDownloads
import com.novelrealm.mobile.core.data.extension.manager.ExtensionFiles
import com.novelrealm.mobile.core.data.extension.manager.ExtensionManager
import com.novelrealm.mobile.core.data.extension.manager.ExtensionTools
import com.novelrealm.mobile.core.data.extension.repos.RepositoryFiles
import com.novelrealm.mobile.core.data.extension.repos.RepositoryStore
import com.novelrealm.mobile.core.data.link.LinkReason
import com.novelrealm.mobile.core.data.migration.migrate.MigrationNovels
import com.novelrealm.mobile.core.data.migration.migrate.MigrationParts
import com.novelrealm.mobile.core.data.migration.search.CandidateRows
import com.novelrealm.mobile.core.data.migration.search.MigrationPickStore
import com.novelrealm.mobile.core.data.novelchange.RemoteFetch
import com.novelrealm.mobile.core.data.novelchange.RemoteNovelUpdate
import com.novelrealm.mobile.core.data.novelsource.NovelSources
import com.novelrealm.mobile.core.data.sitenetwork.SiteBrowsingStore
import com.novelrealm.mobile.core.data.source.browse.BrowsedRows
import com.novelrealm.mobile.core.data.source.browse.BrowsedSites
import com.novelrealm.mobile.core.data.source.browse.Explorer
import com.novelrealm.mobile.core.data.source.browse.FavoriteRows
import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.extensions.ExtensionListRepository
import com.novelrealm.mobile.core.data.source.index.AppBuild
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.index.ExtensionFileStore
import com.novelrealm.mobile.core.data.source.index.ExtensionIndexRepository
import com.novelrealm.mobile.core.data.source.index.bundledExtensions
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.registry.ExtensionSources
import com.novelrealm.mobile.core.data.source.registry.SiteSources
import com.novelrealm.mobile.core.data.source.registry.SourceFactory
import com.novelrealm.mobile.core.data.source.registry.SourceRegistry
import com.novelrealm.mobile.core.data.source.registry.readsSite
import com.novelrealm.mobile.core.data.source.sources.SourceListRepository
import com.novelrealm.mobile.core.data.source.theme.KeiSource
import com.novelrealm.mobile.core.data.startup.AppFolders
import com.novelrealm.mobile.core.preference.settings.NetworkPreferences
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.sitenetwork.dns.DohProvider
import com.novelrealm.mobile.core.sitenetwork.images.ImageCalls
import com.novelrealm.mobile.core.sitenetwork.images.SiteHosts
import com.novelrealm.mobile.core.sitenetwork.images.SourceClient
import com.novelrealm.mobile.core.sitenetwork.sites.SiteHeaders
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetwork
import com.novelrealm.mobile.core.sitenetwork.sites.SiteNetworkConfig
import com.novelrealm.mobile.core.sitenetwork.sites.SiteUserAgent
import com.novelrealm.mobile.core.sitenetwork.webview.WebViewSupport
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrl

private const val SOURCE_LOG_TAG = "Sources"
private const val SITE_LOG_TAG = "Sites"

/**
 * What reading the novel sites needs, apart from the API: the client of the sites with its network settings and what
 * the device keeps of the visits, the index of the extensions and the sources of those the member added, what Explorer
 * reads of them, and the cache of the texts of the chapters read from the sites. The index and every source go through
 * that one client, so through its user agent, Cloudflare, cookies and budget per host. The client reads the settings
 * once, when built.
 */
internal class ExtensionsGraph(
    context: Context,
    private val folders: AppFolders,
    private val scope: CoroutineScope,
    val sourcePreferences: SourcePreferences,
    private val networkPreferences: NetworkPreferences,
) {

    private val appContext: Context = context.applicationContext

    val network: SiteNetwork by lazy {
        val settings = networkPreferences
        val userAgent = SiteUserAgent(WebViewSupport::majorVersion) { settings.defaultUserAgent.get().ifEmpty { null } }
        val cache = File(folders.cache, "site_network_cache")
        val log: (String) -> Unit = { Log.d(SITE_LOG_TAG, it) }
        val verbose = log.takeIf { settings.verboseLogging.get() }
        val doh = DohProvider.fromId(settings.dohProvider.get())

        SiteNetwork(SiteNetworkConfig(appContext, cache, doh, userAgent, verbose))
    }

    val browsingStore: SiteBrowsingStore by lazy {
        SiteBrowsingStore(appContext, network, Dispatchers.Main, Dispatchers.IO)
    }

    val indexRepository: ExtensionIndexRepository by lazy {
        ExtensionIndexRepository(
            indexUrl = BuildConfig.EXTENSIONS_INDEX_URL.toHttpUrl(),
            client = network.client,
            store = ExtensionFileStore(File(folders.noBackup, "extensions")),
            build = AppBuild(bundledExtensions(appContext.assets), ::readsSite),
            ioDispatcher = Dispatchers.IO,
        ).also { scope.followChromeFloor(it.catalog, network.userAgent) }
    }

    // Each source gives the registry of the hosts the budgets it declares, which every client of the sites then keeps;
    // a site whose source fails to build is left out and logged, as Mihon logs an extension that fails to load.
    val sourceRegistry: SourceRegistry by lazy {
        val factory = SourceFactory(
            network.client,
            File(folders.cache, "source_filters"),
            scope,
            budgets = network.rateLimits::limit,
            failures = { site, cause -> Log.e(SOURCE_LOG_TAG, "No source for the site ${site.key}", cause) },
        )

        val stubs: (SiteDefinition) -> Unit = { sourcePreferences.rememberExtension(it.key, it.name, it.language) }

        val sites = SiteSources(indexRepository.catalog, sourcePreferences.addedExtensions.stateIn(scope), factory,
            scope, indexRepository::current, stubs)

        SourceRegistry(sites, ExtensionSources(manager), indexRepository.catalog, scope)
            .also { scope.registerSourceHeaders(it.sources, network.headers) }
    }

    // An engine per format, in the order a list is offered to them.
    private val extensionTools by lazy {
        val root = File(folders.noBackup, "repositories")

        ExtensionTools(ExtensionFiles(File(root, "installed")), RepositoryFiles(root),
            ExtensionDownloads(network.client, Dispatchers.IO), engines = emptyList())
    }

    val manager: ExtensionManager by lazy { ExtensionManager(extensionTools, scope, Dispatchers.IO) }

    val repositories: RepositoryStore by lazy { RepositoryStore(extensionTools, manager, Dispatchers.IO) }

    // As Mihon's: the entries in the cache folder, which the system may clear, their indexes out of it.
    val chapterCache: ChapterCache by lazy {
        val cacheFolders = CacheFolders(File(folders.cache, Downloads.CHAPTER_CACHE_FOLDER),
            File(folders.noBackup, Downloads.CHAPTER_CACHE_FOLDER))

        ChapterCache(cacheFolders, scope, Dispatchers.IO)
    }

    val sourceListRepository by lazy { SourceListRepository(sourceRegistry, sourcePreferences) }

    val extensionListRepository by lazy { ExtensionListRepository(indexRepository, sourcePreferences) }

    val migrationPickStore by lazy { MigrationPickStore() }

    /**
     * The calls of the images, as Mihon's: those of a site through the client of its source, built on first use as for
     * a novel of the library, those of the API through [api].
     */
    fun imageCalls(api: Call.Factory): Call.Factory = ImageCalls(BuildConfig.BASE_URL.toHttpUrl().host, api,
        network.client, sourceClients(indexRepository.catalog, sourceRegistry::sourceOfSite))
}

/** Keeps the Chrome version of the user agent at least at the floor the newest index of the extensions gives. */
internal fun CoroutineScope.followChromeFloor(catalog: StateFlow<ExtensionCatalog>, userAgent: SiteUserAgent) =
    catalog.onEach { userAgent.setChromeVersionFloor(it.userAgentChromeFloor) }.launchIn(this)

/**
 * The client, the headers and the address of the images of the source of the site at a host, that source built on
 * first use by [sourceOfSite]; the hosts of the sites of the [catalog] are read again when it changes.
 */
internal fun sourceClients(
    catalog: StateFlow<ExtensionCatalog>,
    sourceOfSite: (String) -> CatalogueSource?,
): (String) -> SourceClient? {
    val hosts = AtomicReference<Pair<ExtensionCatalog, SiteHosts>?>()

    return { host ->
        val current = catalog.value
        val known = hosts.get()?.takeIf { it.first === current }?.second
            ?: SiteHosts(current.sites.associate { it.key to listOf(it.baseUrl) + it.mirrors + it.coverHosts })
                .also { hosts.set(current to it) }

        (known.siteAt(host)?.let(sourceOfSite) as? HttpSource)?.let { source ->
            SourceClient(source.client, source.headers) { url -> (source as? KeiSource)?.imageUrl(url) ?: url }
        }
    }
}

/** Gives the WebView the headers of each source, so that it opens a page of a site as its source asks for it. */
internal fun CoroutineScope.registerSourceHeaders(
    sources: StateFlow<Map<Long, CatalogueSource>>,
    headers: SiteHeaders,
) = sources.onEach { current ->
    current.values.filterIsInstance<HttpSource>().forEach { headers.register(it.baseUrl, it.headers) }
}.launchIn(this)

/** Explorer on the sites of [extensions] and the rows of [database], through Mihon's [interactors]. */
internal fun explorer(extensions: ExtensionsGraph, database: DatabaseGraph, interactors: ReadingInteractors): Explorer {
    val sites = BrowsedSites(extensions.sourceRegistry, extensions.indexRepository, extensions.sourcePreferences)
    val rows = BrowsedRows(interactors.networkToLocalNovel, interactors.getNovel, database.sourceRepository,
        interactors.getFavorites)
    val favorites = with(interactors) {
        FavoriteRows(toggleFavorite, getCategories, setNovelDefaultChapterFlags, database.sourceRepository,
            database.coverCache, getNovel)
    }

    val candidates = CandidateRows(interactors.networkToLocalNovel, interactors.updateNovelFromRemote,
        interactors.getChapterSummaryByNovelId,
        NovelSources(database.sourceRepository, extensions.sourceRegistry)::of)

    return Explorer(sites, rows, favorites, candidates, Dispatchers.IO)
}

/** The migrations of the library on the sites of [extensions], through Mihon's [interactors]. */
internal fun migrations(extensions: ExtensionsGraph, database: DatabaseGraph, interactors: ReadingInteractors,
    requestLink: suspend (Long, LinkReason) -> Unit): MigrationNovels = with(interactors) {
    val sources = NovelSources(database.sourceRepository, extensions.sourceRegistry)

    // As Mihon migrates in launchIO: the target's site is read and parsed off the screen's thread.
    val fetch: suspend (RemoteFetch) -> RemoteNovelUpdate = { request ->
        withContext(Dispatchers.IO) { updateNovelFromRemote(request) }
    }

    val parts = MigrationParts(sources::of, fetch, getChaptersByNovelId, updateChapter, getCategories,
        setNovelCategories, updateNovel, requestLink)

    MigrationNovels(parts, getNovel, getChapterSummaryByNovelId) { extensions.sourcePreferences.migrationFlags.get() }
}
