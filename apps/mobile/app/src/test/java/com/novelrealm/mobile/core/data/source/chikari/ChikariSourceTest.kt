package com.novelrealm.mobile.core.data.source.chikari

import com.novelrealm.mobile.core.data.source.LoopbackSite
import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.catalogue.ChapterTextException
import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.data.source.catalogue.getChapterList
import com.novelrealm.mobile.core.data.source.catalogue.getChapterListUpdates
import com.novelrealm.mobile.core.data.source.catalogue.getNovelDetails
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.filter.Filter
import com.novelrealm.mobile.core.data.source.filter.FilterLabel
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.http.HttpException
import com.novelrealm.mobile.core.data.source.http.RateLimitInterceptor
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.recorded
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.sitenetwork.ratelimit.RateLimit
import com.sun.net.httpserver.HttpExchange
import java.io.Closeable
import java.io.File
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val SLUG = "i-shall-seal-the-heavens"

private val CHIKARI = SiteDefinition(
    schema = 1,
    revision = 1,
    minAppEngine = 1,
    key = "chikari",
    name = "Chikari",
    language = "en",
    baseUrl = "https://chikari.moe",
    kotlin = "Chikari",
)

/** chikari.moe as recorded under src/test/resources/extensions/chikari, its texts synthetic. */
private fun recordedSite(request: Request): SiteAnswer? {
    val path = request.url.encodedPath

    return when (path) {
        "/api/series" -> SiteAnswer(recorded("chikari/series.json"))
        "/api/genres" -> SiteAnswer(recorded("chikari/genres.json"))
        "/api/novels/$SLUG" -> SiteAnswer(recorded("chikari/novel.json"))
        "/api/novels/$SLUG/chapters" -> SiteAnswer(recorded("chikari/chapters.json"))
        "/api/novels/$SLUG/chapters/1/read" -> SiteAnswer(recorded("chikari/read.json"))
        "/api/novels/$SLUG/chapters/3/read" -> SiteAnswer(recorded("chikari/read-locked.json"))
        "/api/novels/$SLUG/chapters/4/read" -> SiteAnswer(recorded("chikari/read-markup.json"))
        else -> null
    }
}

/** The chapters of a long list, numbered from 1 to its length, which the site lists the newest first. */
private const val LONG_LIST = 301
private val LONG_NOVEL = SNovel(url = "/novels/long", title = "")

/** How long a later page waits at most before it is answered, should the first never be given. */
private const val LATE_ANSWER_SECONDS = 5L

private fun HttpExchange.offset(): Int =
    requestURI.query.split('&').first { it.startsWith("offset=") }.substringAfter('=').toInt()

/** The chapters of a list long enough that the pages asked at once cannot all leave together. */
private const val LONGER_LIST = 1000

/** How long a test waits at most for the site to be asked what it expects. */
private val ASKED_WITHIN = 5.seconds

/** How long the calls of a list stopped take at most to end, well before the site answers those it holds. */
private val CANCELED_WITHIN = 1.seconds

/** The page at [offset] of a list whose newest chapter is [newest], of [size] chapters at most, whatever was asked. */
private fun chapterPage(offset: Int, newest: Int, size: Int = 100): String {
    val numbers = (newest - offset) downTo maxOf(newest - offset - size + 1, 1)
    val items = numbers.joinToString(",") { """{"number":$it,"title":"Chapter $it"}""" }

    return """{"items":[$items],"total":$newest}"""
}

private fun HttpExchange.answer(json: String) {
    val bytes = json.toByteArray()

    sendResponseHeaders(200, bytes.size.toLong())
    responseBody.use { it.write(bytes) }
}

/** Waits until [condition] holds, for [within] at most, and tells whether it does. */
private fun eventually(within: Duration = ASKED_WITHIN, condition: () -> Boolean): Boolean {
    val deadline = System.nanoTime() + within.inWholeNanoseconds

    while (!condition() && System.nanoTime() < deadline) Thread.sleep(10)

    return condition()
}

/**
 * A list of [LONGER_LIST] chapters whose site answers its first page at once and holds the others until [release],
 * noting in [asked] the offset of each page as it is asked.
 */
private class HeldList : Closeable {
    val asked = CopyOnWriteArrayList<Int>()
    val release = CountDownLatch(1)

    val site = LoopbackSite { exchange ->
        val offset = exchange.offset()

        asked += offset

        if (offset > 0) release.await(LATE_ANSWER_SECONDS, TimeUnit.SECONDS)

        exchange.answer(chapterPage(offset, LONGER_LIST))
    }

    override fun close() {
        release.countDown()
        site.close()
    }
}

/**
 * A dispatcher of one thread that runs the task given last first: no dispatcher promises to start coroutines in the
 * order they were created, and this one starts them in the opposite order.
 */
private fun latestFirstDispatcher(): ExecutorCoroutineDispatcher {
    val tasks = object : LinkedBlockingDeque<Runnable>() {
        override fun offer(element: Runnable): Boolean = offerFirst(element)
    }

    return ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, tasks).asCoroutineDispatcher()
}

class ChikariSourceTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val filterScope = CoroutineScope(Job())

    private fun source(site: SiteStub) =
        ChikariSource(CHIKARI, site.client, FilterDataCache(File(folder.root, "chikari.json"), filterScope))

    @Test
    fun thePopularNovelsAreTheNovelsOfTheCatalogueByPopularity() = runTest {
        val site = SiteStub(::recordedSite)

        val page = source(site).getPopularNovel(2)

        assertEquals(listOf("/api/series?type=novel&offset=36&limit=36&sort=popular"), site.paths)
        assertEquals(listOf("/novels/$SLUG", "/novels/a-quiet-river"), page.novels.map { it.url })
        assertEquals("I Shall Seal the Heavens", page.novels.first().title)
        assertEquals("https://cdn.example.org/novels/413/cover.webp", page.novels.first().thumbnailUrl)
        assertEquals(listOf(SNovel.Status.COMPLETED, SNovel.Status.ONGOING), page.novels.map { it.status })
        assertNull(page.novels.last().thumbnailUrl)
        assertTrue(page.hasNextPage)
    }

    @Test
    fun theLatestUpdatesAreTheNovelsOfTheCatalogueByTheirLastChapter() = runTest {
        val site = SiteStub(::recordedSite)

        source(site).getLatestUpdates(1)

        assertEquals(listOf("/api/series?type=novel&offset=0&limit=36&sort=updated"), site.paths)
    }

    @Test
    fun theLastPageOfTheCatalogueHasNoNextPage() = runTest {
        val site = SiteStub { SiteAnswer("""{"items":[{"slug":"last","title":"Last"}],"total":73}""") }

        assertFalse(source(site).getPopularNovel(3).hasNextPage)
    }

    @Test
    fun aSearchSendsItsQueryItsSortItsStatusAndItsGenres() = runTest {
        val site = SiteStub(::recordedSite)
        val filters = chikariFilters(listOf(Genre("action", "Action"), Genre("fantasy", "Fantasy")))
        val genres = filters.filterIsInstance<GenresFilter>().single().state

        filters.filterIsInstance<SortFilter>().single().state = 1
        filters.filterIsInstance<StatusFilter>().single().state = 2
        genres.first().state = Filter.TriState.STATE_INCLUDE
        genres.last().state = Filter.TriState.STATE_EXCLUDE

        source(site).getSearchNovel(1, " demon ", filters)

        assertEquals(
            listOf(
                "/api/series?type=novel&offset=0&limit=36&q=demon&sort=top_rated&status=completed&genre=action" +
                    "&genre_exclude=fantasy",
            ),
            site.paths,
        )
    }

    @Test
    fun aSearchWithoutFiltersSortsByPopularityOverEveryStatus() = runTest {
        val site = SiteStub(::recordedSite)

        source(site).getSearchNovel(1, "demon", FilterList())

        assertEquals(listOf("/api/series?type=novel&offset=0&limit=36&q=demon&sort=popular"), site.paths)
    }

    @Test
    fun theDetailsNameTheAuthorTheGenresAndTheOtherTitles() = runTest {
        val site = SiteStub(::recordedSite)
        val listed = SNovel(url = "/novels/$SLUG", title = "Listed title")

        val novel = source(site).getNovelDetails(listed)

        assertEquals(listOf("/api/novels/$SLUG"), site.paths)
        assertEquals("/novels/$SLUG", novel.url)
        assertEquals("I Shall Seal the Heavens", novel.title)
        assertEquals("耳根", novel.author)
        assertNull(novel.artist)
        assertEquals(listOf("Action", "Fantasy"), novel.genres)
        assertEquals(listOf("Demon Sealer", "ISSTH", "我欲封天"), novel.altTitles)
        assertEquals("A synthetic description.\n\nSecond paragraph.", novel.description)
        assertEquals(SNovel.Status.COMPLETED, novel.status)
        assertTrue(novel.initialized)
    }

    @Test
    fun theChaptersComeNewestFirstAndThoseWithoutANumberAreLeftOut() = runTest {
        val site = SiteStub(::recordedSite)

        val chapters = source(site).getChapterList(SNovel(url = "/novels/$SLUG", title = ""))

        assertEquals(listOf("/api/novels/$SLUG/chapters?offset=0&limit=500"), site.paths)
        assertEquals(listOf("/novels/$SLUG/3", "/novels/$SLUG/2.5", "/novels/$SLUG/1"), chapters.map { it.url })
        assertEquals(listOf(3f, 2.5f, 1f), chapters.map { it.chapterNumber })
        assertEquals(listOf("Chapter 3: Synthetic", "", "Chapter 1"), chapters.map { it.name })
        assertEquals(Instant.parse("2025-07-31T05:32:59.262915Z").toEpochMilli(), chapters.first().dateUpload)
        assertEquals(0L, chapters.last().dateUpload)
    }

    @Test
    fun aChapterIsNumberedByItsTitleAndAskedByTheSitesNumber() = runTest {
        val site = SiteStub {
            SiteAnswer("""{"items":[{"number":866,"title":"Chapter 859"},""" +
                """{"number":862,"title":"Chapter 858 - Island Survival (3)"},{"number":1,"title":"Prologue"}],""" +
                """"total":3}""")
        }

        val chapters = source(site).getChapterList(SNovel(url = "/novels/tale", title = ""))

        assertEquals(listOf("/novels/tale/866" to 859f, "/novels/tale/862" to 858f, "/novels/tale/1" to 0f),
            chapters.map { it.url to it.chapterNumber })
    }

    @Test
    fun aLongChapterListIsReadPageAfterPageByTheLargestTheSiteServes() = runTest {
        val site = SiteStub { request ->
            val (offset, limit) = listOf("offset", "limit").map { request.url.queryParameter(it)!!.toInt() }

            SiteAnswer(chapterPage(offset, LONGER_LIST, size = limit))
        }

        val chapters = source(site).getChapterList(LONG_NOVEL)

        assertEquals(listOf(0, 500).map { "/api/novels/long/chapters?offset=$it&limit=500" }, site.paths.sorted())
        assertEquals((LONGER_LIST downTo 1).map { "/novels/long/$it" }, chapters.map { it.url })
    }

    @Test
    fun anEmptyPageBeforeTheTotalFailsTheListRatherThanDroppingItsChapters() = runTest {
        val site = SiteStub { request ->
            val offset = checkNotNull(request.url.queryParameter("offset")).toInt()

            SiteAnswer(if (offset == 100) """{"items":[],"total":$LONG_LIST}""" else chapterPage(offset, LONG_LIST))
        }

        val failure = runCatching { source(site).getChapterList(LONG_NOVEL) }.exceptionOrNull()

        assertEquals("chapter pagination", (failure as? PageChangedException)?.what)
    }

    @Test
    fun theTextOfAChapterIsTheBodyTheSiteServesAsIs() = runTest {
        val site = SiteStub(::recordedSite)
        val served = Json.parseToJsonElement(recorded("chikari/read.json")).jsonObject.getValue("body").jsonPrimitive

        val text = source(site).getChapterText(SChapter(url = "/novels/$SLUG/1", name = "Chapter 1"))

        assertEquals(listOf("/api/novels/$SLUG/chapters/1/read"), site.paths)
        assertEquals(served.content, text)
        assertTrue(text.contains(" ") && text.contains("\r\n") && text.endsWith("<Skill Acquired> stays as served.\n"))
    }

    @Test
    fun theTextOfAChapterWithMarkupIsReadAsHtmlWithoutAnyTagShowing() = runTest {
        val site = SiteStub(::recordedSite)

        val text = source(site).getChapterText(SChapter(url = "/novels/$SLUG/4", name = "Chapter 4"))

        assertEquals(
            listOf(
                "CH4 A Synthetic Heading",
                "A synthetic line with emphasis and a <Skill Acquired> notice.",
                "A synthetic paragraph of its own.",
            ),
            text.lines(),
        )
    }

    @Test
    fun aLockedChapterFailsAsLocked() = runTest {
        val site = SiteStub(::recordedSite)

        val failure = runCatching { source(site).getChapterText(SChapter(url = "/novels/$SLUG/3", name = "")) }
        val locked = failure.exceptionOrNull() as? ChapterTextException.Locked

        assertEquals("https://chikari.moe/novels/$SLUG/3", locked?.url)
        assertEquals("chikari.moe", locked?.host)
    }

    @Test
    fun aChapterWithoutTextFailsAsMissing() = runTest {
        val site = SiteStub { SiteAnswer("""{"body":" \n ","locked":false}""") }

        val failure = runCatching { source(site).getChapterText(SChapter(url = "/novels/$SLUG/2", name = "")) }

        assertTrue(failure.exceptionOrNull() is ChapterTextException.Missing)
    }

    @Test
    fun theGenresAreFetchedOnceThenOfferedAmongTheFilters() = runTest {
        val site = SiteStub(::recordedSite)
        val source = source(site)

        val before = source.getFilterList()

        filterScope.coroutineContext.job.children.toList().forEach { it.join() }

        val after = source.getFilterList()

        assertEquals(FilterLabel.FETCH_HINT.key, before.last().name)
        assertEquals(listOf("/api/genres?novels=true"), site.paths)
        assertEquals(
            listOf("action", "fantasy"),
            after.filterIsInstance<GenresFilter>().single().state.map { it.slug },
        )
    }

    @Test
    fun theSourceAsksThreeRequestsASecondOfItsHostWithoutAnInterval() {
        val source = source(SiteStub(::recordedSite))
        val limiter = source.client.networkInterceptors.filterIsInstance<RateLimitInterceptor>().single()
        val window = limiter.ruleFor("https://chikari.moe/api/series".toHttpUrl())?.window

        assertEquals(listOf(RateLimit(3, 1.seconds)), source.hostBudgets)
        assertEquals(Triple(3, 1.seconds, Duration.ZERO), window?.let { Triple(it.permits, it.period, it.interval) })
        assertNull(limiter.ruleFor("https://cdn.chikari.moe/cover.webp".toHttpUrl()))
    }

    @Test
    fun theRateLimitHoldsTheHostOfTheSiteAndSparesThatOfItsCovers() = LoopbackSite().use { site ->
        val source = loopbackSource(site)

        assertTrue(site.calls(4, source.client, "chikari.test", "/api/series") >= 1.seconds)
        assertTrue(site.calls(4, source.client, "cdn.chikari.test", "/cover.webp") < 400.milliseconds)
    }

    @Test
    fun aLongChapterListIsGivenPageByPageTheFirstBeforeTheOthersAreAnswered() {
        val release = CountDownLatch(1)
        val laterAnswered = AtomicInteger()
        val asked = CopyOnWriteArrayList<Int>()

        LoopbackSite { exchange ->
            val offset = exchange.offset()

            asked += offset

            if (offset > 0) {
                release.await(LATE_ANSWER_SECONDS, TimeUnit.SECONDS)
                laterAnswered.incrementAndGet()
            }

            // A chapter released once the first page was served moves every later page down by one.
            exchange.answer(chapterPage(offset, newest = if (offset == 0) LONG_LIST else LONG_LIST + 1))
        }.use { site ->
            val source = loopbackSource(site)
            var answeredBeforeFirst: Int? = null
            val started = System.nanoTime()

            val snapshots = runBlocking {
                source.getChapterListUpdates(LONG_NOVEL).onEach {
                    if (answeredBeforeFirst == null) answeredBeforeFirst = laterAnswered.get()

                    release.countDown()
                }.toList()
            }

            val elapsed = (System.nanoTime() - started).nanoseconds

            assertEquals(0, answeredBeforeFirst)
            assertEquals(listOf(0, 100, 200, 300), asked.sorted())
            assertEquals(listOf(100, 199, 299, 301), snapshots.map { it.size })
            assertEquals((LONG_LIST downTo 1).map { "/novels/long/$it" }, snapshots.last().map { it.url })
            assertTrue(elapsed >= 1.seconds)
            assertEquals(snapshots.last(), runBlocking { source.getChapterList(LONG_NOVEL) })
        }
    }

    @Test
    fun aPageThatFailsAfterTheFirstEndsTheListWithItsErrorOnceThePagesBeforeAreGiven() = LoopbackSite { exchange ->
        val offset = exchange.offset()

        if (offset == 200) exchange.sendResponseHeaders(500, -1) else exchange.answer(chapterPage(offset, LONG_LIST))
    }.use { site ->
        val snapshots = mutableListOf<List<SChapter>>()

        val failure = runCatching {
            runBlocking { loopbackSource(site).getChapterListUpdates(LONG_NOVEL).collect { snapshots += it } }
        }.exceptionOrNull()

        assertEquals(listOf(100, 200), snapshots.map { it.size })
        assertEquals(500, (failure as? HttpException)?.code)
    }

    @Test
    fun aChapterReleasedWhileTheListLoadsLeavesItsOldestChapterAskedAfterThePagesPlanned() {
        val asked = CopyOnWriteArrayList<Int>()

        LoopbackSite { exchange ->
            val offset = exchange.offset()

            asked += offset

            // The first page counts 300 chapters, the others 301: the oldest moves to a fourth page.
            exchange.answer(chapterPage(offset, newest = if (offset == 0) 300 else 301))
        }.use { site ->
            val chapters = runBlocking { loopbackSource(site).getChapterList(LONG_NOVEL) }

            assertEquals(listOf(0, 100, 200, 300), asked.sorted())
            assertEquals((300 downTo 1).map { "/novels/long/$it" }, chapters.map { it.url })
        }
    }

    @Test
    fun thePagesOfAListAreAskedInTheirOrderWhateverTheOrderTheDispatcherRunsThem() = HeldList().use { held ->
        latestFirstDispatcher().use { dispatcher ->
            val job = CoroutineScope(dispatcher).launch {
                loopbackSource(held.site).getChapterListUpdates(LONG_NOVEL).collect {}
            }

            val inFlight = eventually { held.asked.size == 4 }

            runBlocking { job.cancelAndJoin() }

            assertTrue(inFlight)
            assertEquals(listOf(0, 100, 200, 300), held.asked.sorted())
        }
    }

    @Test
    fun aCollectorThatStopsCancelsThePagesInFlightAndThoseWaitingTheirTurn() = HeldList().use { held ->
        Executors.newFixedThreadPool(4).asCoroutineDispatcher().use { dispatcher ->
            val source = loopbackSource(held.site)
            val job = CoroutineScope(dispatcher).launch { source.getChapterListUpdates(LONG_NOVEL).collect {} }
            val inFlight = eventually { held.asked.size == 4 }
            val started = System.nanoTime()

            runBlocking { job.cancelAndJoin() }

            val stopping = (System.nanoTime() - started).nanoseconds
            val callsCanceled = eventually(CANCELED_WITHIN) { source.client.dispatcher.runningCallsCount() == 0 }

            held.release.countDown()
            Thread.sleep(1.seconds.inWholeMilliseconds + 200)

            assertTrue(inFlight)
            assertTrue(stopping < CANCELED_WITHIN)
            assertTrue(callsCanceled)
            assertEquals(listOf(0, 100, 200, 300), held.asked.sorted())
        }
    }

    @Test
    fun aCollectorThatTakesTheFirstPagesStopsTheOthers() = HeldList().use { held ->
        held.release.countDown()

        val source = loopbackSource(held.site)
        val snapshots = runBlocking { source.getChapterListUpdates(LONG_NOVEL).take(2).toList() }
        val callsCanceled = eventually(CANCELED_WITHIN) { source.client.dispatcher.runningCallsCount() == 0 }
        val askedWhenStopped = held.asked.size

        Thread.sleep(1.seconds.inWholeMilliseconds + 200)

        assertEquals(listOf(100, 200), snapshots.map { it.size })
        assertTrue(callsCanceled)
        assertEquals(askedWhenStopped, held.asked.size)
        assertTrue(held.asked.size < LONGER_LIST / 100)
    }

    @Test
    fun theAddressOfANovelOrOfOneOfItsChaptersPastedInTheSearchOpensTheNovel() = runTest {
        val site = SiteStub(::recordedSite)
        val source = source(site)

        val novel = source.getSearchNovel(1, "https://chikari.moe/novels/$SLUG", FilterList()).novels.single()
        val chapter = source.getSearchNovel(1, "https://chikari.moe/novels/$SLUG/12?from=home", FilterList())
        val genres = source.getSearchNovel(1, "https://chikari.moe/genres/action", FilterList())

        assertEquals("/novels/$SLUG", novel.url)
        assertEquals(listOf(novel), chapter.novels)
        assertEquals(emptyList<SNovel>(), genres.novels)
        assertEquals(List(2) { "/api/novels/$SLUG" }, site.paths)
    }

    private fun loopbackSource(site: LoopbackSite): ChikariSource {
        val filters = FilterDataCache(File(folder.root, "filters.json"), filterScope)

        return ChikariSource(CHIKARI.copy(baseUrl = site.address("chikari.test")), site.client, filters)
    }
}
