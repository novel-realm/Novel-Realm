package com.novelrealm.mobile.core.data.source.index

import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val FOLDER = "/o/r/main/extensions/"
private const val INDEX_URL = "https://raw.example.org${FOLDER}index.json"
private const val LOGO_PATH = "icons/alpha.png"
private const val NOT_MODIFIED = 304

// The tests compare bytes and their sha256 only: no logo is decoded here.
private val LOGO_1 = "the first logo of alpha".encodeToByteArray()
private val LOGO_2 = "the second logo of alpha".encodeToByteArray()

private fun site(key: String, language: String = "en"): ByteArray =
    """{"schema":1,"revision":1,"minAppEngine":1,"key":"$key","name":"Alpha","language":"$language",""".plus(
        """"baseUrl":"https://alpha.example.org","kotlin":"Chikari","icon":"$LOGO_PATH"}""",
    ).encodeToByteArray()

private val ALPHA = site("alpha")
private val ALPHA_FR = site("alpha-fr", "fr")

private fun entry(key: String, bytes: ByteArray, language: String, icon: ExtensionIcon?): String {
    val logo = icon?.let { ""","icon":{"path":"${it.path}","sha256":"${it.sha256}"}""" }.orEmpty()

    return """{"key":"$key","path":"sites/$language/$key.json","revision":1,"minAppEngine":1,""" +
        """"sha256":"${sha256Hex(bytes)}","name":"Alpha","language":"$language"$logo}"""
}

/** An index of revision [revision] where alpha, and alpha-fr when [withFrench], name the logo [icon]. */
private fun index(revision: Int, icon: ExtensionIcon?, withFrench: Boolean = false): ByteArray {
    val sites = listOfNotNull(entry("alpha", ALPHA, "en", icon), entry("alpha-fr", ALPHA_FR, "fr", icon)
        .takeIf { withFrench })

    return """{"schema":1,"revision":$revision,"minAppEngine":1,"themes":[],"sites":[${sites.joinToString(",")}]}"""
        .encodeToByteArray()
}

private val ICON_1 = ExtensionIcon(LOGO_PATH, sha256Hex(LOGO_1))
private val ICON_2 = ExtensionIcon(LOGO_PATH, sha256Hex(LOGO_2))

/** The APK of these tests: alpha and its first logo. */
private val BUNDLED = mapOf("index.json" to index(1, ICON_1), "sites/en/alpha.json" to ALPHA, LOGO_PATH to LOGO_1)

/** GitHub serving [files], by their path under the folder of the extensions, each with [etag]. */
private fun github(files: Map<String, ByteArray>, etag: String? = null) = SiteStub { request ->
    files[request.url.encodedPath.removePrefix(FOLDER)]?.let { bytes ->
        SiteAnswer(bytes.decodeToString(), headers = listOfNotNull(etag?.let { "ETag" to it }).toMap())
    }
}

/** The logos of the sites: listed by the index with their sha256, bundled, refreshed, never fatal. */
class ExtensionIndexRepositoryIconsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val store by lazy { ExtensionFileStore(folder.newFolder("extensions")) }

    private fun TestScope.repository(site: SiteStub, bundled: Map<String, ByteArray> = BUNDLED) =
        ExtensionIndexRepository(INDEX_URL.toHttpUrl(), site.client, store, AppBuild(bundled::get) { _, _ -> true },
            StandardTestDispatcher(testScheduler))

    @Test
    fun theBundledLogoOfASiteIsReadFromTheApkWithoutTheNetwork() = runTest {
        val network = github(emptyMap())
        val repository = repository(network)

        val catalog = repository.current()

        assertEquals(mapOf("alpha" to ICON_1), catalog.icons)
        assertArrayEquals(LOGO_1, repository.iconBytes(ICON_1))
        assertEquals(emptyList<String>(), network.paths)
    }

    @Test
    fun aNewLogoIsDownloadedOnceForTheLanguagesThatShareIt() = runTest {
        val remote = github(mapOf("index.json" to index(2, ICON_2, withFrench = true),
            "sites/fr/alpha-fr.json" to ALPHA_FR, LOGO_PATH to LOGO_2))
        val repository = repository(remote)

        assertEquals(IndexRefresh.UPDATED, repository.refresh())
        assertEquals(listOf("${FOLDER}index.json", "${FOLDER}sites/fr/alpha-fr.json", "$FOLDER$LOGO_PATH"),
            remote.paths)
        assertEquals(mapOf("alpha" to ICON_2, "alpha-fr" to ICON_2), repository.catalog.value.icons)
        assertArrayEquals(LOGO_2, repository.iconBytes(ICON_2))
    }

    @Test
    fun aLogoThatFailsToDownloadKeepsTheBundledOneAndSpoilsNoSite() = runTest {
        val remote = github(mapOf("index.json" to index(2, ICON_2, withFrench = true),
            "sites/fr/alpha-fr.json" to ALPHA_FR))
        val repository = repository(remote)

        assertEquals(IndexRefresh.UPDATED, repository.refresh())
        assertEquals(2, repository.catalog.value.revision)
        assertEquals(listOf("alpha", "alpha-fr"), repository.catalog.value.sites.map { it.key })
        assertEquals(mapOf("alpha" to ICON_1), repository.catalog.value.icons)
        assertNull(repository.iconBytes(ICON_2))
    }

    @Test
    fun aLogoWhoseBytesDifferFromItsSha256IsNeitherKeptNorDrawn() = runTest {
        val remote = github(mapOf("index.json" to index(2, ICON_2), LOGO_PATH to "altered".encodeToByteArray()))
        val bundled = BUNDLED - LOGO_PATH
        val repository = repository(remote, bundled)

        repository.refresh()

        assertEquals(emptyMap<String, ExtensionIcon>(), repository.catalog.value.icons)
        assertNull(repository.iconBytes(ICON_2))
        assertNull(store.read(LOGO_PATH))
    }

    @Test
    fun aLogoOutsideTheFolderOfTheExtensionsIsNeverFetched() = runTest {
        val escaping = ExtensionIcon("../secrets/alpha.png", ICON_2.sha256)
        val remote = github(mapOf("index.json" to index(2, escaping)))
        val repository = repository(remote)

        repository.refresh()

        assertEquals(listOf("${FOLDER}index.json"), remote.paths)
        assertEquals(mapOf("alpha" to ICON_1), repository.catalog.value.icons)
        assertNull(repository.iconBytes(escaping))
    }

    @Test
    fun aLogoTheNewestIndexNoLongerNamesIsNoLongerDrawn() = runTest {
        val remote = github(mapOf("index.json" to index(2, icon = null)))
        val repository = repository(remote)

        assertEquals(IndexRefresh.UPDATED, repository.refresh())
        assertEquals(listOf("alpha"), repository.catalog.value.sites.map { it.key })
        assertEquals(emptyMap<String, ExtensionIcon>(), repository.catalog.value.icons)
        assertEquals(emptyMap<String, ExtensionIcon>(), repository(github(emptyMap())).current().icons)
    }

    @Test
    fun aLogoThatFailedIsFetchedAgainWhenTheIndexAnswersA304() = runTest {
        repository(github(mapOf("index.json" to index(2, ICON_2)), etag = "\"v2\"")).refresh()

        val unchanged = SiteStub { request ->
            when (request.url.encodedPath.removePrefix(FOLDER)) {
                "index.json" -> SiteAnswer("", NOT_MODIFIED).takeIf { request.header("If-None-Match") == "\"v2\"" }
                LOGO_PATH -> SiteAnswer(LOGO_2.decodeToString())
                else -> null
            }
        }

        val repository = repository(unchanged)

        assertEquals(IndexRefresh.UNCHANGED, repository.refresh())
        assertEquals(listOf("${FOLDER}index.json", "$FOLDER$LOGO_PATH"), unchanged.paths)
        assertEquals(mapOf("alpha" to ICON_2), repository.catalog.value.icons)
        assertArrayEquals(LOGO_2, repository.iconBytes(ICON_2))
    }
}
