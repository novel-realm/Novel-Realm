package com.novelrealm.mobile.core.data.source.theme

import com.novelrealm.mobile.core.sitenetwork.checks.Unattended
import com.novelrealm.mobile.core.sitenetwork.sites.BrowserCheckException
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val GENRES = JsonArray(listOf(JsonPrimitive("action"), JsonPrimitive("fantasy")))
private const val GENRES_URL = "https://example.org/genres"

class FilterDataCacheTest {

    @get:Rule
    val folder = TemporaryFolder()

    private var now = 1_000_000L

    private val file by lazy { File(folder.root, "filters/site.json") }

    private fun cache(scope: CoroutineScope = CoroutineScope(Job() + Dispatchers.Unconfined)) =
        FilterDataCache(file, scope) { now }

    @Test
    fun nothingIsKeptUntilAFetchSucceeds() = runTest {
        val cache = cache()

        assertNull(cache.read())

        cache.refresh { GENRES }?.join()

        assertEquals(FilterDataCache.Kept(GENRES, fresh = true), cache.read())
        assertEquals(FilterDataCache.Kept(GENRES, fresh = true), cache().read())
    }

    @Test
    fun dataOlderThanThreeDaysIsKeptButNoLongerFresh() = runTest {
        val cache = cache()

        cache.refresh { GENRES }?.join()
        now = file.lastModified() + 4.days.inWholeMilliseconds

        assertEquals(FilterDataCache.Kept(GENRES, fresh = false), cache.read())
    }

    @Test
    fun refreshingStaleGenresCanAskForAPageWhenOpeningOneSite() = runTest {
        val cache = cache()

        cache.refresh { GENRES }?.join()
        now = file.lastModified() + 4.days.inWholeMilliseconds

        val refresh = checkNotNull(cache.refresh {
            assertNull(currentCoroutineContext()[Unattended.Key])
            JsonArray(listOf(JsonPrimitive("historical")))
        })

        refresh.join()

        assertEquals(JsonArray(listOf(JsonPrimitive("historical"))), cache.read()?.data)
        assertNull(currentCoroutineContext()[Unattended.Key])
    }

    @Test
    fun threeRefusedChecksInSearchStillLetTheMemberLoadGenresOnTheSite() = runTest {
        val cache = cache()
        val requests = mutableListOf<Unattended?>()

        withContext(Unattended) {
            repeat(3) {
                checkNotNull(cache.refresh {
                    requests += currentCoroutineContext()[Unattended.Key]

                    throw BrowserCheckException(GENRES_URL)
                }).join()
            }
        }

        assertEquals(List(3) { Unattended }, requests)
        assertNull(cache.read())
        checkNotNull(cache.refresh { GENRES }).join()
        assertEquals(GENRES, cache.read()?.data)
    }

    @Test
    fun aRefusedCheckDoesNotClearEarlierFailuresOrCountAsTheThird() = runTest {
        val cache = cache()
        val failing: suspend () -> JsonElement = { throw IOException("offline") }

        repeat(2) { checkNotNull(cache.refresh(fetch = failing)).join() }
        checkNotNull(cache.refresh { throw BrowserCheckException(GENRES_URL) }).join()

        val third = cache.refresh(fetch = failing)

        third?.join()

        assertNotNull(third)
        assertNull(cache.refresh { GENRES })
    }

    @Test
    fun openingASiteDuringASilentRequestRetriesOnlyAfterARefusedCheck() = runTest {
        val cache = cache()
        val release = CompletableDeferred<Unit>()
        val search = withContext(Unattended) {
            cache.refresh {
                release.await()

                throw BrowserCheckException(GENRES_URL)
            }
        }

        val visit = cache.refresh {
            assertNull(currentCoroutineContext()[Unattended.Key])
            GENRES
        }

        assertNull(cache.read())
        release.complete(Unit)
        search?.join()
        visit?.join()

        assertEquals(GENRES, cache.read()?.data)
    }

    @Test
    fun aVisitUsesTheSuccessfulGenreRequestAlreadyStartedByTheSearch() = runTest {
        val cache = cache()
        val release = CompletableDeferred<JsonElement>()
        var retries = 0
        val search = withContext(Unattended) { cache.refresh { release.await() } }
        val visit = cache.refresh { GENRES.also { retries++ } }

        release.complete(GENRES)
        search?.join()
        visit?.join()

        assertEquals(0, retries)
        assertEquals(GENRES, cache.read()?.data)
    }

    @Test
    fun threeFailuresInARowStopTheFetchesUntilTheNextLaunch() = runTest {
        val cache = cache()
        val failing: suspend () -> JsonElement = { throw IOException("offline") }

        repeat(3) { cache.refresh(fetch = failing)?.join() }

        assertNull(cache.refresh { GENRES })
        assertNull(cache.read())
    }

    @Test
    fun aFetchIsNotStartedWhileAnotherRuns() = runTest {
        val cache = cache()
        val release = CompletableDeferred<JsonElement>()

        val first = cache.refresh { release.await() }
        val second = cache.refresh { GENRES }

        release.complete(GENRES)
        first?.join()

        assertNotNull(first)
        assertNull(second)
        assertTrue(cache.read()?.fresh == true)
    }

    @Test
    fun aFetchThatFailsInTheSourceDoesNotBringTheAppDown() = runTest {
        val cache = cache()

        val job = cache.refresh { error("The site changed its page") }

        job?.join()

        assertFalse(job?.isCancelled ?: true)
        assertNull(cache.read())
    }

    // The filters are built on the main thread: the file is read in the scope of the cache, never by its caller.
    @Test
    fun theFileIsReadInTheScopeOfTheCacheNeverByItsCaller() = runTest {
        cache().refresh { GENRES }?.join()

        val reopened = cache(CoroutineScope(Job() + StandardTestDispatcher(testScheduler)))
        val before = reopened.read()

        runCurrent()

        assertNull(before)
        assertEquals(FilterDataCache.Kept(GENRES, fresh = true), reopened.read())
    }

    @Test
    fun aRefreshAsksTheSiteNothingWhileTheFileHoldsFreshDataUnlessForced() = runTest {
        cache().refresh { GENRES }?.join()

        var fetches = 0
        val reopened = cache(CoroutineScope(Job() + StandardTestDispatcher(testScheduler)))

        reopened.refresh { GENRES.also { fetches++ } }
        runCurrent()

        val asked = fetches

        reopened.refresh(force = true) { GENRES.also { fetches++ } }
        runCurrent()

        assertEquals(0, asked)
        assertEquals(1, fetches)
    }
}
