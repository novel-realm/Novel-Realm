package com.novelrealm.mobile.core.data.source.theme

import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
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
