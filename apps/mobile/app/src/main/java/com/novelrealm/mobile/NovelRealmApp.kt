// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile

import android.app.ActivityManager
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.res.Configuration as DeviceConfiguration
import android.os.LocaleList
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.work.Configuration
import androidx.work.DelegatingWorkerFactory
import androidx.work.WorkManager
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowRgb565
import coil3.request.crossfade
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.novelrealm.mobile.app.notify.delivery.PushComponents
import com.novelrealm.mobile.app.notify.delivery.PushComponentsOwner
import com.novelrealm.mobile.app.notify.delivery.PushSources
import com.novelrealm.mobile.app.notify.direct.MessageDeliveryWorker
import com.novelrealm.mobile.app.notify.display.createPushChannels
import com.novelrealm.mobile.app.startup.DeferredStart
import com.novelrealm.mobile.app.startup.TaskRestart
import com.novelrealm.mobile.app.startup.enableStrictMode
import com.novelrealm.mobile.app.startup.warmTextStack
import com.novelrealm.mobile.core.data.card.prints.image.CardImageMapper
import com.novelrealm.mobile.core.data.card.prints.work.CardWorker
import com.novelrealm.mobile.core.data.card.shown.PlainCardFetcher
import com.novelrealm.mobile.core.data.cleanup.CleanupWorker
import com.novelrealm.mobile.core.data.cover.CoverFetching
import com.novelrealm.mobile.core.data.cover.NovelCoverFetcher
import com.novelrealm.mobile.core.data.cover.NovelCoverKeyer
import com.novelrealm.mobile.core.data.download.manager.DownloadManager
import com.novelrealm.mobile.core.data.download.manager.Downloads
import com.novelrealm.mobile.core.data.download.work.DownloadsOwner
import com.novelrealm.mobile.core.data.download.work.createDownloadChannels
import com.novelrealm.mobile.core.data.language.AppLocale
import com.novelrealm.mobile.core.data.language.LocalizedContext
import com.novelrealm.mobile.core.data.language.MemberLanguageSync
import com.novelrealm.mobile.core.data.libraryupdate.notify.LibraryUpdateAction
import com.novelrealm.mobile.core.data.libraryupdate.notify.LibraryUpdateOwner
import com.novelrealm.mobile.core.data.messagework.MessageWorker
import com.novelrealm.mobile.core.data.messagework.deliverAll
import com.novelrealm.mobile.core.data.seed.SeedReading
import com.novelrealm.mobile.core.data.seed.SeedReceiver
import com.novelrealm.mobile.core.data.seed.SeedShelves
import com.novelrealm.mobile.core.data.seed.SeedStores
import com.novelrealm.mobile.core.data.seed.SyntheticLibrary
import com.novelrealm.mobile.core.data.source.siteicon.LinkedIconMapper
import com.novelrealm.mobile.core.data.source.siteicon.SiteIconFetcher
import com.novelrealm.mobile.core.data.source.siteicon.SiteIconKeyer
import com.novelrealm.mobile.core.data.startup.DeferredWorkerFactory
import com.novelrealm.mobile.core.ui.date.DateFormatOwner
import com.novelrealm.mobile.core.ui.image.BrokenImageLog
import com.novelrealm.mobile.core.ui.image.DuplicateImageInterceptor
import com.novelrealm.mobile.core.ui.opening.RoutePreparation
import com.novelrealm.mobile.core.ui.report.ReportOwner
import com.novelrealm.mobile.core.ui.report.Reporting
import com.novelrealm.mobile.di.AppContainer
import com.novelrealm.mobile.di.AppContainerOwner
import com.novelrealm.mobile.di.startCards
import com.novelrealm.mobile.feature.novel.overview.NovelRoute
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val CROSSFADE_MILLIS = 300

private const val RELEASE_BUILD = "release"

private const val IMAGE_LOG_TAG = "Images"

// The single page the library kept before it kept a file per tab.
private const val RETIRED_LIBRARY_SNAPSHOT = "library-snapshot"

// The disk cache of Coil 2, whose entries Coil 3 cannot read: Coil 3 keeps its own, of the same size, in
// coil3_disk_cache.
private const val RETIRED_IMAGE_CACHE = "image_cache"

// The searches of the server's catalogue, which Explorer no longer has: it searches the sources.
private const val RETIRED_CATALOGUE_QUERIES = "catalogue-queries"

// The files of the stores that Mihon's preference store replaced, its one file holding their settings now.
private val RETIRED_PREFERENCE_FILES = listOf("library-display", "catalogue-display", "source-preferences",
    "migration-preferences", "site-network-settings")

class NovelRealmApp : Application(), ReportOwner, AppContainerOwner, PushComponentsOwner, DownloadsOwner,
    LibraryUpdateOwner, DateFormatOwner, Configuration.Provider, SingletonImageLoader.Factory {
    override lateinit var appContainer: AppContainer
        private set

    override val dateFormat get() = appContainer.dateFormat

    private val taskRestart by lazy { TaskRestart(ContextCompat.getMainExecutor(this), ::restartTask) }
    private val localized by lazy { LocalizedContext(this) }
    private var locales: LocaleList? = null
    private lateinit var deferredStart: DeferredStart

    override val reports = Reporting { appContainer.sessionStore.userId() }

    override val pushComponents: PushComponents by lazy {
        with(appContainer) {
            PushComponents(
                context = localized,
                sources = PushSources(sessionStore, notificationRepository, pushStore, pushDeviceRepository,
                    { conversationRepository }, relationshipRepository.restrictionChanges,
                    relationshipRepository.answeredRequests, messagingLiveRepository.alertChanges, bellChanges) {
                    sync.onPush(it)
                },
                scope = appScope,
            )
        }
    }

    override val downloadManager: DownloadManager get() = appContainer.downloads.manager
    override val downloadScope: CoroutineScope get() = appContainer.appScope

    override fun onLibraryUpdateAction(action: LibraryUpdateAction) = appContainer.libraryUpdates.onAction(action)

    private fun syntheticLibrary(): SyntheticLibrary = with(appContainer.database) {
        val shelves = SeedShelves(sourceRepository, categoryRepository, novelRepository, novelCategoryRepository)
        val reading = SeedReading(chapterListRepository, chapterRepository, historyRepository)

        SyntheticLibrary(SeedStores(shelves, reading, File(filesDir, Downloads.DOWNLOADS_FOLDER)), SeedReceiver::log)
    }

    // The manifest removes the default initializer of WorkManager, which would build the workers by reflection: it
    // initializes on demand from here, with the factory that gives them what they need, built with the first worker.
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(DeferredWorkerFactory(::workerFactory)).build()

    private fun workerFactory() = DelegatingWorkerFactory().apply {
        addFactory(pushComponents.workerFactory)
        addFactory(appContainer.downloads.workerFactory)
        addFactory(appContainer.sync.workerFactory)
        addFactory(MessageDeliveryWorker.Factory(
            appContainer.sessionStore, appContainer.conversationRepository,
        ))

        addFactory(CardWorker.Factory { account -> appContainer.cards.deliver(account) })
        addFactory(MessageWorker.Factory { account -> appContainer.messageOutbox.deliverAll(account) })
        addFactory(appContainer.novelPages.workerFactory)
        appContainer.libraryUpdates.workerFactory.forEach(::addFactory)
        addFactory(CleanupWorker.Factory { appContainer.cleanup })
    }

    override fun onCreate() {
        enableStrictMode()
        super.onCreate()
        AppLocale.applyDefault(this)
        initializeFirebase()
        appContainer = AppContainer(this)
        registerActivityLifecycleCallbacks(appContainer.foreground)
        registerActivityLifecycleCallbacks(taskRestart)
        // The database of the session's profile opens now, its sync built off the main thread; a switch of account
        // starts the task again, so that no screen of the other profile's rows comes back.
        appContainer.appScope.launch {
            appContainer.sync.start(restart = taskRestart::request, stopping = { appContainer.downloads.closing() },
                closing = { appContainer.libraryUpdates.closing() }, joined = ::announceJoined)
            appContainer.sync.followForeground(appContainer.foreground.shown)
        }

        // The banner themes the first frame, and the theme and the dates come from the preferences: the files of the
        // first screens are read off the main thread before the activity shows them.
        appContainer.startupReads
        appContainer.appScope.launch { warmTextStack() }
        RoutePreparation.register(NovelRoute.preparer(appContainer.appScope, { appContainer.novelPages.page },
            { appContainer.novelPages.marks }))
        appContainer.appScope.launch { appContainer.sessionStore.restore() }
        // As Mihon's AndroidSourceManager, built on its own scope: the client of the sites, the index and the sources
        // read their files off the main thread, before the first screen asks for them.
        appContainer.appScope.launch { appContainer.sourceRegistry }
        appContainer.appScope.launch { RETIRED_PREFERENCE_FILES.forEach(::deleteSharedPreferences) }
        appContainer.appScope.launch { deleteSharedPreferences(RETIRED_LIBRARY_SNAPSHOT) }
        appContainer.appScope.launch { deleteSharedPreferences(RETIRED_CATALOGUE_QUERIES) }
        appContainer.appScope.launch { File(cacheDir, RETIRED_IMAGE_CACHE).deleteRecursively() }

        // The seed of the benchmarks and the phone checks: a constant comparison, so R8 strips it from the release.
        if (BuildConfig.BUILD_TYPE != RELEASE_BUILD) {
            SeedReceiver.register(this, appContainer.appScope, ::syntheticLibrary)
        }

        val startedAt = System.currentTimeMillis()

        deferredStart = DeferredStart(appContainer.appScope) {
            pushComponents.start()
            appContainer.appScope.launch { appContainer.composer.sweepImages(startedAt) }
            appContainer.appScope.launch { appContainer.extensionIndexRepository.refreshWhenDue() }
            appContainer.extensionUpdates.start()
            // The queue of the profile comes back, and the reader's text cache is cleared when the settings ask
            appContainer.appScope.launch { appContainer.downloads }
            appContainer.appScope.launch { appContainer.novelPages.followSignIn() }
            appContainer.libraryUpdates.start()
            CleanupWorker.enqueue(WorkManager.getInstance(this@NovelRealmApp))
            appContainer.startCards(startedAt)
            with(appContainer) {
                sessionStore.register(MemberLanguageSync(appScope, appLanguageStore.language) { language ->
                    userRepository.syncLanguage(language)
                })
            }
        }

        deferredStart.launch()
    }

    // Android keeps the name a channel was created with: a change of language, in the app or in the settings of
    // Android, names the channels again. Their ids, which the server reads, never change.
    override fun onConfigurationChanged(newConfig: DeviceConfiguration) {
        super.onConfigurationChanged(newConfig)
        AppLocale.applyDefault(this)

        if (newConfig.locales == locales) return

        locales = newConfig.locales
        appContainer.appLanguageStore.refresh()
        createPushChannels(localized)
        createDownloadChannels(localized)
        appContainer.libraryUpdates.createChannels()
        appContainer.extensionUpdates.createChannel()
    }

    /** Plan 2.12's one line after a first sign-in: the reading of this phone joined the account. */
    private fun announceJoined() {
        ContextCompat.getMainExecutor(this).execute {
            Toast.makeText(localized, R.string.account_first_sign_in_joined, Toast.LENGTH_LONG).show()
        }
    }

    /** Opens the app again in a new task, on the link that waits on the activity [left], if any. */
    private fun restartTask(left: Activity) {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return

        left.intent.data?.let { link -> intent.setAction(Intent.ACTION_VIEW).data = link }
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    }

    /** The activity, [restored] or new, drew its first frame: the push and the downloads may start. */
    fun onFirstFrame(restored: Boolean) {
        deferredStart.onFirstFrame()
        deferredStart.afterStart { appContainer.extensionUpdates.onOpen(restored) }
    }

    /** Back in the app, perhaps from the settings of Android: the server learns what changed. */
    fun onAppVisible() = deferredStart.afterStart { pushComponents.onAppVisible() }

    // As Mihon's App.newImageLoader: Coil would otherwise start a thread per image, and an OkHttp client of its own
    // with a second pool of connections to the API. As Mihon's covers, an image of a site goes through the client of
    // its source, so its cookies, Cloudflare and the budget of its host, and an image of the API shares its pool. The
    // cache headers are ignored, Coil 3's default: an image keeps its URL only while it is unchanged (uploads are named
    // after a UUID), so a disk hit draws at once, without asking first. The memory and disk caches keep Coil's default
    // sizes, a fifth of the app's memory class and 2% of the free disk between 10 and 250 MB, as in Coil 2. With the
    // verbose logging of the network settings, on by default in a debug build, each image that failed goes to the log,
    // as Mihon's DebugLogger does; as Mihon's, the setting applies from the next start, the loader being built once.
    // The logos of the sites, as Mihon's extension icons, come from the files of the extensions at hand, never from the
    // network; those of the extensions of a repository come from the address its list gives. A novel of the phone's
    // database, or its cover, is fetched as Mihon's covers are, a library novel's cover kept in the cover cache.
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val animatorScale = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        // The sources are read when a cover is fetched, on Coil's fetcher threads, never while the loader is built.
        val covers = CoverFetching(lazy { appContainer.imageCalls }, appContainer.database.coverCache) {
            appContainer.sourceClients.of(it)
        }

        return ImageLoader.Builder(context)
            .components {
                add(CardImageMapper { appContainer.cardPrints })
                add(PlainCardFetcher.Factory { appContainer.plainCards })
                add(NovelCoverFetcher.novelFactory(covers))
                add(NovelCoverFetcher.novelCoverFactory(covers))
                add(NovelCoverKeyer.forNovel())
                add(NovelCoverKeyer.forNovelCover())
                add(OkHttpNetworkFetcherFactory(callFactory = { appContainer.imageCalls }))
                add(SiteIconFetcher.Factory { appContainer.extensionIndexRepository.iconBytes(it) })
                add(SiteIconKeyer())
                add(LinkedIconMapper())
                add(DuplicateImageInterceptor())
            }
            .crossfade((CROSSFADE_MILLIS * animatorScale).toInt())
            .allowRgb565(getSystemService(ActivityManager::class.java).isLowRamDevice)
            .fetcherCoroutineContext(appContainer.network.imageFetches)
            .decoderCoroutineContext(appContainer.network.imageDecodes)
            .apply {
                if (appContainer.networkPreferences.verboseLogging.get()) {
                    eventListener(BrokenImageLog { Log.w(IMAGE_LOG_TAG, it) })
                }
            }
            .build()
    }

    /**
     * Firebase from the values of BuildConfig, as the google-services plugin would from its JSON file, which the app
     * does without; the manifest removes the provider that would try first. A build with a blank value has no push.
     */
    private fun initializeFirebase() {
        val values = listOf(
            BuildConfig.FIREBASE_PROJECT_ID,
            BuildConfig.FIREBASE_APPLICATION_ID,
            BuildConfig.FIREBASE_API_KEY,
            BuildConfig.FIREBASE_SENDER_ID,
        )

        if (values.any { it.isBlank() } || FirebaseApp.getApps(this).isNotEmpty()) return

        val options = FirebaseOptions.Builder()
            .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
            .setApplicationId(BuildConfig.FIREBASE_APPLICATION_ID)
            .setApiKey(BuildConfig.FIREBASE_API_KEY)
            .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID)
            .build()

        FirebaseApp.initializeApp(this, options)
    }
}
