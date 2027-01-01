package com.novelrealm.mobile.core.data.source.index

import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.index.UnavailableExtension.Reason.BROKEN
import com.novelrealm.mobile.core.data.source.index.UnavailableExtension.Reason.NEEDS_NEWER_APP
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val FOLDER = "/o/r/main/extensions/"
private const val INDEX_URL = "https://raw.example.org${FOLDER}index.json"
private const val NOT_MODIFIED = 304

private fun site(key: String, revision: Int, schema: Int = 1): ByteArray =
    """{"schema":$schema,"revision":$revision,"minAppEngine":1,"key":"$key","name":"${key.uppercase()}",""".plus(
        """"language":"en","baseUrl":"https://$key.example.org","kotlin":"Chikari","future":{"kept":false}}""",
    ).encodeToByteArray()

private fun entry(key: String, bytes: ByteArray, revision: Int, minAppEngine: Int = 1): String =
    """{"key":"$key","path":"sites/en/$key.json","revision":$revision,"minAppEngine":$minAppEngine,""" +
        """"sha256":"${sha256Hex(bytes)}","name":"${key.uppercase()}","language":"en"}"""

private fun index(revision: Int, vararg sites: String, schema: Int = 1): ByteArray =
    """{"schema":$schema,"revision":$revision,"minAppEngine":1,"userAgentChromeFloor":150,"themes":[],""".plus(
        """"sites":[${sites.joinToString(",")}]}""",
    ).encodeToByteArray()

private val ALPHA_1 = site("alpha", 1)
private val ALPHA_2 = site("alpha", 2)
private val BETA_1 = site("beta", 1)
private val BETA_2 = site("beta", 2)
private val GAMMA = site("gamma", 1)
private val GAMMA_2 = site("gamma", 2)

/** The APK of these tests: alpha and beta at their first revision. */
private val BUNDLED = mapOf(
    "index.json" to index(1, entry("alpha", ALPHA_1, 1), entry("beta", BETA_1, 1)),
    "sites/en/alpha.json" to ALPHA_1,
    "sites/en/beta.json" to BETA_1,
)

/** GitHub serving [files], by their path under the folder of the extensions, the index with [etag]. */
private fun github(files: Map<String, ByteArray>, etag: String? = null) = SiteStub { request ->
    files[request.url.encodedPath.removePrefix(FOLDER)]?.let { bytes ->
        SiteAnswer(bytes.decodeToString(), headers = listOfNotNull(etag?.let { "ETag" to it }).toMap())
    }
}

private val offline = SiteStub { throw IOException("offline") }

class ExtensionIndexRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val store by lazy { ExtensionFileStore(folder.newFolder("extensions")) }

    /** The time of the device, which the tests move forward. */
    private var now = 0L

    private fun TestScope.repository(site: SiteStub, bundled: Map<String, ByteArray> = BUNDLED) =
        ExtensionIndexRepository(
            indexUrl = INDEX_URL.toHttpUrl(),
            client = site.client,
            store = store,
            build = AppBuild(bundled::get) { _, _ -> true },
            ioDispatcher = StandardTestDispatcher(testScheduler),
            clock = { now },
        )

    private val ExtensionIndexRepository.revisions get() = catalog.value.sites.associate { it.key to it.revision }

    @Test
    fun theCatalogAtHandNeverWaitsForTheIndexOfTheNetwork() = runTest {
        val answered = CountDownLatch(1)
        val repository = repository(SiteStub {
            answered.await()

            throw IOException("offline")
        })

        val refresh = async { repository.refresh() }
        val asked = async { repository.current() }

        runCurrent()

        val outcome = asked.isCompleted to refresh.isCompleted

        answered.countDown()

        assertEquals(true to false, outcome)
        assertEquals(listOf("alpha", "beta"), asked.await().sites.map { it.key })
        assertEquals(IndexRefresh.FAILED, refresh.await())
    }

    @Test
    fun offlineTheCatalogComesFromTheFilesOfTheApk() = runTest {
        val repository = repository(offline)

        assertEquals(IndexRefresh.FAILED, repository.refresh())
        assertEquals(mapOf("alpha" to 1, "beta" to 1), repository.revisions)
        assertEquals(150, repository.catalog.value.userAgentChromeFloor)
    }

    @Test
    fun aNewRevisionDownloadsOnlyTheFilesThatChangedAndKeepsThem() = runTest {
        val remote = github(
            mapOf(
                "index.json" to index(2, entry("alpha", ALPHA_2, 2), entry("beta", BETA_1, 1)),
                "sites/en/alpha.json" to ALPHA_2,
            ),
        )

        val outcome = repository(remote).refresh()
        val reopened = repository(offline).current()

        assertEquals(IndexRefresh.UPDATED, outcome)
        assertEquals(listOf("${FOLDER}index.json", "${FOLDER}sites/en/alpha.json"), remote.paths)
        assertEquals(mapOf("alpha" to 2, "beta" to 1), reopened.sites.associate { it.key to it.revision })
        assertEquals(150, reopened.userAgentChromeFloor)
    }

    @Test
    fun anUnchangedIndexCostsA304() = runTest {
        val files = mapOf("index.json" to index(2, entry("alpha", ALPHA_2, 2)), "sites/en/alpha.json" to ALPHA_2)
        val first = github(files, etag = "\"v2\"")
        val second = SiteStub { request ->
            SiteAnswer("", NOT_MODIFIED).takeIf { request.header("If-None-Match") == "\"v2\"" }
        }

        repository(first).refresh()

        val outcome = repository(second).refresh()

        assertEquals(IndexRefresh.UNCHANGED, outcome)
        assertEquals("\"v2\"", second.requests.single().header("If-None-Match"))
    }

    @Test
    fun aLaunchAsksForTheIndexOnceADayAtMost() = runTest {
        val remote = github(mapOf("index.json" to index(1, entry("alpha", ALPHA_1, 1))), etag = "\"v1\"")
        val repository = repository(remote)

        repository.refreshWhenDue()
        now += TimeUnit.HOURS.toMillis(23)

        val early = repository.refreshWhenDue()

        now += TimeUnit.HOURS.toMillis(2)
        repository.refreshWhenDue()

        assertEquals(IndexRefresh.UNCHANGED, early)
        assertEquals(listOf("${FOLDER}index.json", "${FOLDER}index.json"), remote.paths)
    }

    @Test
    fun aRefreshThatFailedWaitsItsDayAsWellButTheExtensionsScreenAsksAtOnce() = runTest {
        val repository = repository(offline)
        val remote = github(mapOf("index.json" to index(1, entry("alpha", ALPHA_1, 1))))

        assertEquals(IndexRefresh.FAILED, repository.refreshWhenDue())
        assertEquals(IndexRefresh.UNCHANGED, repository(remote).refreshWhenDue())
        assertEquals(emptyList<String>(), remote.paths)
        assertEquals(IndexRefresh.UPDATED, repository(remote).refresh())
    }

    @Test
    fun anIndexOlderThanTheOneAtHandIsIgnored() = runTest {
        val bundled = BUNDLED + ("index.json" to index(3, entry("alpha", ALPHA_1, 1), entry("beta", BETA_1, 1)))
        val files = mapOf("index.json" to index(2, entry("alpha", ALPHA_2, 2)), "sites/en/alpha.json" to ALPHA_2)
        val repository = repository(github(files), bundled)

        assertEquals(IndexRefresh.UNCHANGED, repository.refresh())
        assertEquals(mapOf("alpha" to 1, "beta" to 1), repository.revisions)
        assertNull(store.read("index.json"))
    }

    @Test
    fun aFileThatDiffersFromItsSha256BreaksNoOtherFile() = runTest {
        val remote = github(
            mapOf(
                "index.json" to index(2, entry("alpha", ALPHA_2, 2), entry("beta", BETA_2, 2)),
                "sites/en/alpha.json" to site("alpha", 2, schema = 1) + " ".encodeToByteArray(),
                "sites/en/beta.json" to BETA_2,
            ),
            etag = "\"v2\"",
        )

        val repository = repository(remote)

        repository.refresh()

        assertEquals(mapOf("alpha" to 1, "beta" to 2), repository.revisions)
        assertNull(store.read("index.etag"))
        assertNull(store.read("sites/en/alpha.json"))
    }

    @Test
    fun aFileForANewerAppIsListedAsUnavailable() = runTest {
        val delta = site("delta", 1, schema = 2)
        val remote = github(
            mapOf(
                "index.json" to index(
                    2,
                    entry("gamma", GAMMA, 1, minAppEngine = AppEngine.VERSION + 1),
                    entry("delta", delta, 1),
                ),
                "sites/en/delta.json" to delta,
            ),
        )

        val repository = repository(remote)

        repository.refresh()

        assertEquals(listOf("${FOLDER}index.json", "${FOLDER}sites/en/delta.json"), remote.paths)
        assertEquals(emptyList<String>(), repository.catalog.value.sites.map { it.key })
        assertEquals(
            listOf("gamma", "delta").map { UnavailableExtension(it, it.uppercase(), "en", NEEDS_NEWER_APP) },
            repository.catalog.value.unavailable,
        )
    }

    @Test
    fun anEntryOutsideTheFolderOfTheExtensionsIsNeverFetched() = runTest {
        val stray = site("stray", 1)
        val outside = entry("stray", stray, 1).replace("sites/en/stray.json", "../../stray.json")
        val remote = github(mapOf("index.json" to index(2, outside)))
        val repository = repository(remote)

        repository.refresh()

        assertEquals(listOf("${FOLDER}index.json"), remote.paths)
        assertEquals(
            listOf(UnavailableExtension("stray", "STRAY", "en", BROKEN)),
            repository.catalog.value.unavailable,
        )
    }

    @Test
    fun anIndexForANewerAppIsIgnored() = runTest {
        val remote = github(mapOf("index.json" to index(9, entry("alpha", ALPHA_2, 2), schema = 2)))
        val repository = repository(remote)

        assertEquals(IndexRefresh.UNCHANGED, repository.refresh())
        assertEquals(mapOf("alpha" to 1, "beta" to 1), repository.revisions)
    }

    // A site the member added from a downloaded index, and that the APK does not carry, keeps its copy at hand.
    @Test
    fun aFileARefreshCouldNotFetchStaysAtTheRevisionAtHand() = runTest {
        val first = github(mapOf("index.json" to index(2, entry("gamma", GAMMA, 1)), "sites/en/gamma.json" to GAMMA))
        val second = github(mapOf("index.json" to index(3, entry("gamma", GAMMA_2, 2))))
        val third = github(
            mapOf("index.json" to index(3, entry("gamma", GAMMA_2, 2)), "sites/en/gamma.json" to GAMMA_2),
        )

        repository(first).refresh()
        repository(second).refresh()

        val reopened = repository(offline).current()

        repository(third).refresh()

        assertEquals(mapOf("gamma" to 1), reopened.sites.associate { it.key to it.revision })
        assertEquals(mapOf("gamma" to 2), repository(offline).current().sites.associate { it.key to it.revision })
    }

    @Test
    fun aLaunchStillReadsTheBundledSitesWhenTheTimeOfTheCheckCannotBeWritten() = runTest {
        val repository = repository(offline)

        folder.root.resolve("extensions/index.checked").mkdir()

        assertEquals(IndexRefresh.FAILED, repository.refreshWhenDue())
        assertEquals(mapOf("alpha" to 1, "beta" to 1), repository.revisions)
    }
}
