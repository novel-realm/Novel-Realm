package com.novelrealm.mobile.core.data.source

import com.novelrealm.mobile.core.data.extension.PhoneOfExtensions
import com.novelrealm.mobile.core.data.extension.noExtensions
import com.novelrealm.mobile.core.data.extension.phoneWithoutRepository
import com.novelrealm.mobile.core.data.source.extensions.ExtensionListRepository
import com.novelrealm.mobile.core.data.source.index.AppBuild
import com.novelrealm.mobile.core.data.source.index.AppEngine
import com.novelrealm.mobile.core.data.source.index.ExtensionFileStore
import com.novelrealm.mobile.core.data.source.index.ExtensionIndexRepository
import com.novelrealm.mobile.core.data.source.index.sha256Hex
import com.novelrealm.mobile.core.data.source.registry.ExtensionSources
import com.novelrealm.mobile.core.data.source.registry.SiteSources
import com.novelrealm.mobile.core.data.source.registry.SourceFactory
import com.novelrealm.mobile.core.data.source.registry.SourceRegistry
import com.novelrealm.mobile.core.data.source.registry.readsSite
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.Preference
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** The slug of the novel the recorded answers of chikari.moe describe. */
const val RECORDED_SLUG = "i-shall-seal-the-heavens"

/** The request of the text of chapter 1 of [RECORDED_SLUG]. */
const val RECORDED_READ = "/api/novels/$RECORDED_SLUG/chapters/1/read"

private const val UNAVAILABLE = 503
private const val INDEX_URL = "https://raw.example.org/o/r/main/extensions/index.json"

/**
 * A site of the index of the tests. Each is read by the Chikari source, so that every site answers as chikari.moe was
 * recorded. Only the index entry is bundled when a site needs a newer engine. A site at [baseUrl] is
 * read there rather than at `https://<key>.example.org`. A site with a [logo] names `icons/<logo>.png`, which the sites
 * of one logo share; its bytes are no image, which the screenshots never decode. A site with an [identity] is a
 * language variant of the site of that key.
 */
data class TestSite(
    val key: String,
    val name: String,
    val language: String = "en",
    val minAppEngine: Int = 1,
    val adult: Boolean = false,
    val baseUrl: String? = null,
    val logo: String? = null,
    val identity: String? = null,
)

/** The path of the logo of [site] in the folder of the extensions, null when it has none. */
fun logoPath(site: TestSite): String? = site.logo?.let { "icons/$it.png" }

/**
 * The extensions of the tests, under [folder]: an index of [sites] bundled as the APK bundles it, with no network for
 * the index, and the recorded answers of chikari.moe for every site, on [ioDispatcher].
 */
class ExtensionsFixture(
    sites: List<TestSite>,
    private val folder: File,
    private val ioDispatcher: CoroutineDispatcher,
) {

    /** The sites that answer nothing but an error, by the key of each. */
    var failing = emptySet<String>()

    val site = SiteStub { request ->
        if (request.url.host.substringBefore('.') in failing) SiteAnswer("", UNAVAILABLE) else recordedChikari(request)
    }

    val index = ExtensionIndexRepository(
        indexUrl = INDEX_URL.toHttpUrl(),
        client = site.client,
        store = ExtensionFileStore(File(folder, "extensions")),
        build = AppBuild(bundledFiles(sites)::get, ::readsSite),
        ioDispatcher = ioDispatcher,
    )

    /**
     * The sources of the sites in [added], built in [scope] as the app builds them, reading through [network], beside
     * those [installed] from the repositories.
     */
    fun registry(
        added: Preference<Set<String>>,
        scope: CoroutineScope,
        network: OkHttpClient = site.client,
        installed: ExtensionSources = noExtensions(folder, scope),
    ): SourceRegistry {
        val factory = SourceFactory(network, File(folder, "filters"), scope)

        val sites = SiteSources(index.catalog, added.stateIn(scope), factory, scope, index::current)

        return SourceRegistry(sites, installed, index.catalog, scope)
    }

    /** The extensions Explorer lists: the sites, and what the repositories of [phone] offer. */
    fun list(preferences: SourcePreferences, phone: PhoneOfExtensions) =
        ExtensionListRepository(index, phone.store, phone.manager, preferences, ioDispatcher)

    /** The extensions Explorer lists on a phone without any repository. */
    fun list(preferences: SourcePreferences, scope: CoroutineScope) =
        list(preferences, phoneWithoutRepository(folder, scope))
}

private fun bundledFiles(sites: List<TestSite>): Map<String, ByteArray> {
    val files = sites.filter { it.minAppEngine <= AppEngine.VERSION }
        .associate { "sites/${it.language}/${it.key}.json" to it.file() }
    val logos = sites.mapNotNull(::logoPath).associateWith { "the logo at $it".encodeToByteArray() }
    val entries = sites.map { it.entry(files["sites/${it.language}/${it.key}.json"], logos) }
    val index = """{"schema":1,"revision":1,"minAppEngine":1,"userAgentChromeFloor":150,"themes":[],""" +
        """"sites":[${entries.joinToString(",")}]}"""

    return files + logos + ("index.json" to index.encodeToByteArray())
}

private fun TestSite.file(): ByteArray {
    val rating = if (adult) "mixed" else "safe"
    val address = baseUrl ?: "https://$key.example.org"

    return ("""{"schema":1,"revision":1,"minAppEngine":$minAppEngine,"key":"$key","name":"$name",""" +
        """"language":"$language","baseUrl":"$address","kotlin":"Chikari","contentRating":"$rating"}""")
        .encodeToByteArray()
}

private fun TestSite.entry(file: ByteArray?, logos: Map<String, ByteArray>): String {
    val icon = logoPath(this)?.let { path ->
        ""","icon":{"path":"$path","sha256":"${sha256Hex(logos.getValue(path))}"}"""
    }

    val family = identity?.let { ""","identity":"$it"""" }

    return """{"key":"$key","path":"sites/$language/$key.json","revision":1,"minAppEngine":$minAppEngine,""" +
        """"sha256":"${sha256Hex(file ?: ByteArray(0))}","name":"$name","language":"$language"""" +
        "${icon.orEmpty()}${family.orEmpty()}}"
}

/** chikari.moe as recorded under src/test/resources/extensions/chikari, whatever the host, with its chapter 1. */
private fun recordedChikari(request: Request): SiteAnswer? = when (request.url.encodedPath) {
    "/api/series" -> SiteAnswer(recorded("chikari/series.json"))
    "/api/genres" -> SiteAnswer(recorded("chikari/genres.json"))
    "/api/novels/$RECORDED_SLUG" -> SiteAnswer(recorded("chikari/novel.json"))
    "/api/novels/$RECORDED_SLUG/chapters" -> SiteAnswer(recorded("chikari/chapters.json"))
    RECORDED_READ -> SiteAnswer(recorded("chikari/read.json"))
    else -> null
}
