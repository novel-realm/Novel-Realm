package com.novelrealm.mobile.core.data.source.wattpad

import com.novelrealm.mobile.core.data.source.LoopbackSite
import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.catalogue.ChapterTextException
import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.data.source.catalogue.getChapterList
import com.novelrealm.mobile.core.data.source.catalogue.getNovelDetails
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.http.HttpException
import com.novelrealm.mobile.core.data.source.http.RateLimitInterceptor
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.recorded
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.sitenetwork.ratelimit.RateLimit
import java.io.File
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val LISTED = "fields=stories%28id%2Ctitle%2Ccover%2Cuser%28name%29%2Ccompleted%29"
private const val DETAILS = "fields=id%2Ctitle%2Cdescription%2Ccover%2Cuser%28name%29%2Ccompleted%2Ctags"
private const val PARTS = "%2Cparts%28id%2Ctitle%2CcreateDate%2Cdraft%29"
/** How long a later page waits for the other to be asked: far more than a request takes, far less than a test. */
private const val TOGETHER_SECONDS = 5L

private const val SECOND_PAGE = "/500000002-synthetic-story-one-synthetic-part-2/page/2"

private val WATTPAD = SiteDefinition(
    schema = 1,
    revision = 1,
    minAppEngine = 1,
    key = "wattpad",
    name = "Wattpad",
    language = "en",
    baseUrl = "https://www.wattpad.com",
    kotlin = "Wattpad",
)

/** The address of page [number] of the synthetic part 500000005. */
private fun pageOf(number: Int) = "https://www.wattpad.com/500000005-synthetic/page/$number"

/** A page of a part, linking to [next] when there is one, with [text] in its reading panel, or without the panel. */
private fun partPage(next: String?, text: String? = "A synthetic paragraph.") = buildString {
    append("<html><head>")
    next?.let { append("""<link rel="next" href="$it" />""") }
    append("</head><body>")
    text?.let { append("""<div class="panel panel-reading"><pre><p>$it</p></pre></div>""") }
    append("</body></html>")
}

/** The data a page of the part 500000005 prefetches, which says it has [pages] pages, and its story more. */
private fun prefetched(pages: Int) = """<script>window.prefetched = {"part.500000005.metadata":{"data":""" +
    """{"id":500000005,"length":9000,"dedication":{},"pages":$pages,"group":{"id":"1","pages":99}}}};</script>"""

/** www.wattpad.com as recorded under src/test/resources/extensions/wattpad, its texts synthetic. */
private fun recordedSite(request: Request): SiteAnswer? = when (request.url.encodedPath) {
    "/api/v3/stories" -> SiteAnswer(recorded("wattpad/stories.json"))
    "/api/v3/stories/400000001" -> SiteAnswer(recorded("wattpad/story.json"))
    "/500000001" -> SiteAnswer(recorded("wattpad/part.html"))
    "/500000002" -> SiteAnswer(recorded("wattpad/part-page-1.html"))
    SECOND_PAGE -> SiteAnswer(recorded("wattpad/part-page-2.html"))
    "/500000004" -> SiteAnswer(recorded("wattpad/part-locked.html"))
    else -> null
}

class WattpadSourceTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun source(site: SiteStub, language: String = "en") = WattpadSource(
        WATTPAD.copy(key = if (language == "en") "wattpad" else "wattpad-$language", language = language),
        site.client,
        FilterDataCache(File(folder.root, "wattpad.json"), CoroutineScope(Job())),
    )

    @Test
    fun thePopularNovelsAreTheHotStoriesOfTheLanguageOfTheSite() = runTest {
        val site = SiteStub(::recordedSite)

        val page = source(site).getPopularNovel(2)

        assertEquals(listOf("/api/v3/stories?filter=hot&language=1&limit=50&offset=50&$LISTED"), site.paths)
        assertEquals(listOf("/story/400000001", "/story/400000002", "/story/400000003"), page.novels.map { it.url })
        assertEquals("Synthetic Story One", page.novels.first().title)
        assertEquals("synthetic_writer_1", page.novels.first().author)
        assertEquals("https://img.wattpad.com/cover/400000001-256-k100001.jpg", page.novels.first().thumbnailUrl)
        assertEquals(SNovel.Status.COMPLETED, page.novels[1].status)
        assertEquals(SNovel.Status.ONGOING, page.novels.last().status)
        assertTrue(page.hasNextPage)
    }

    @Test
    fun theLatestUpdatesAreTheNewStoriesAndTheFrenchSiteAsksForFrench() = runTest {
        val site = SiteStub(::recordedSite)

        source(site).getLatestUpdates(1)
        source(site, language = "fr").getPopularNovel(1)

        assertEquals(
            listOf(
                "/api/v3/stories?filter=new&language=1&limit=50&offset=0&$LISTED",
                "/api/v3/stories?filter=hot&language=2&limit=50&offset=0&$LISTED",
            ),
            site.paths,
        )
    }

    @Test
    fun aListingEndsWithoutANextAddressOnAnEmptyPageOrAtTheLastOffsetTheSiteServes() = runTest {
        val story = """{"id":"1","title":"Last"}"""
        val withoutNext = source(SiteStub { SiteAnswer("""{"stories":[$story]}""") }).getPopularNovel(1)
        val empty = source(SiteStub { SiteAnswer("""{"stories":[],"nextUrl":"x"}""") }).getPopularNovel(2)
        val last = source(SiteStub { SiteAnswer("""{"stories":[$story],"nextUrl":"x"}""") }).getPopularNovel(30)

        assertFalse(withoutNext.hasNextPage)
        assertFalse(empty.hasNextPage)
        assertFalse(last.hasNextPage)
    }

    @Test
    fun aStoryListedTwiceOnOnePageIsShownOnce() = runTest {
        val site = SiteStub { SiteAnswer("""{"stories":[{"id":"7","title":"A"},{"id":7,"title":"A"},{"id":""}]}""") }

        val page = source(site).getPopularNovel(1)

        assertEquals(listOf("/story/7"), page.novels.map { it.url })
    }

    @Test
    fun aSearchByWordsSendsTheWordsAloneAndTheLanguageInItsCookie() = runTest {
        val site = SiteStub(::recordedSite)
        val source = source(site, language = "fr")
        val filters = source.getFilterList()

        filters.filterIsInstance<CategoryFilter>().single().state = 1
        source.getSearchNovel(1, " dragon ", filters)

        val sent = source.client.cookieJar.loadForRequest(site.requests.single().url)

        assertEquals(listOf("/api/v3/stories?query=dragon&limit=50&offset=0&$LISTED"), site.paths)
        assertEquals(listOf("lang=2"), sent.map { "${it.name}=${it.value}" })
    }

    @Test
    fun aSearchWithoutWordsListsTheOrderAndTheCategoryChosen() = runTest {
        val site = SiteStub(::recordedSite)
        val source = source(site)
        val newest = source.getFilterList().apply { filterIsInstance<SortFilter>().single().state = 1 }
        val fantasy = source.getFilterList().apply {
            filterIsInstance<SortFilter>().single().state = 1
            filterIsInstance<CategoryFilter>().single().state = 4
        }

        source.getSearchNovel(1, "", newest)
        source.getSearchNovel(2, "", fantasy)
        source.getSearchNovel(1, "", FilterList())

        assertEquals(
            listOf(
                "/api/v3/stories?filter=new&language=1&limit=50&offset=0&$LISTED",
                "/api/v3/stories?filter=hot&language=1&category=3&limit=50&offset=50&$LISTED",
                "/api/v3/stories?filter=hot&language=1&limit=50&offset=0&$LISTED",
            ),
            site.paths,
        )
    }

    @Test
    fun theFiltersAreTheOrderAndTheTwentyTwoCategoriesOfTheSite() = runTest {
        val filters = source(SiteStub(::recordedSite)).getFilterList()
        val sorts = filters.filterIsInstance<SortFilter>().single().values.toList()
        val categories = filters.filterIsInstance<CategoryFilter>().single()

        assertEquals(4, filters.size)
        assertEquals(listOf("sort_popular", "sort_updated"), sorts)
        assertEquals(23, categories.values.size)
        assertEquals("any", categories.values.first())
        assertEquals(19, categories.apply { state = 22 }.categoryId())
    }

    @Test
    fun theDetailsNameTheWriterTheTagsWhetherTheStoryIsCompleteAndItsLargeCover() = runTest {
        val site = SiteStub(::recordedSite)

        val novel = source(site).getNovelDetails(SNovel(url = "/story/400000001", title = "Listed"))

        assertEquals(listOf("/api/v3/stories/400000001?$DETAILS"), site.paths)
        assertEquals("/story/400000001", novel.url)
        assertEquals("Synthetic Story One", novel.title)
        assertEquals("synthetic_writer_1", novel.author)
        assertEquals("A synthetic description.\n\nIts second paragraph.", novel.description)
        assertEquals(listOf("synthetic", "fantasy", "romance"), novel.genres)
        assertEquals(SNovel.Status.ONGOING, novel.status)
        assertEquals("https://img.wattpad.com/cover/400000001-512-k100001.jpg", novel.thumbnailUrl)
        assertTrue(novel.initialized)
    }

    @Test
    fun theChaptersAreThePublishedPartsNewestFirstNumberedByTheirNames() = runTest {
        val site = SiteStub(::recordedSite)

        val chapters = source(site).getChapterList(SNovel(url = "/story/400000001", title = ""))

        assertEquals(listOf("/api/v3/stories/400000001?$DETAILS$PARTS"), site.paths)
        assertEquals(listOf("/500000004", "/500000003", "/500000002", "/500000001"), chapters.map { it.url })
        assertEquals(listOf(4f, -1f, 2f, 1f), chapters.map { it.chapterNumber })
        assertEquals(listOf("Synthetic part 4", "", "Synthetic part 2", "Synthetic part 1"), chapters.map { it.name })
        assertEquals(Instant.parse("2021-10-22T02:22:25Z").toEpochMilli(), chapters.last().dateUpload)
    }

    @Test
    fun theDetailsAndTheChaptersTogetherCostOneRequest() = runTest {
        val site = SiteStub(::recordedSite)
        val listed = SNovel(url = "/story/400000001", title = "")

        val update = source(site).getNovelUpdate(listed, emptyList(), fetchDetails = true, fetchChapters = true)

        assertEquals("Synthetic Story One", update.novel().title)
        assertEquals(4, update.chapters().size)
        assertEquals(1, site.paths.size)
    }

    @Test
    fun theAddressOfAStoryOrOfOneOfItsPartsPastedInTheSearchOpensThatStory() = runTest {
        val site = SiteStub(::recordedSite)
        val source = source(site)

        val story = source.getSearchNovel(1, "https://wattpad.com/story/400000001-synthetic-story-one", FilterList())
        val part = source.getSearchNovel(1, "https://www.wattpad.com/500000001-synthetic", FilterList())
        val writer = source.getSearchNovel(1, "https://www.wattpad.com/user/synthetic_writer_1", FilterList())

        assertEquals(listOf("/story/400000001"), story.novels.map { it.url })
        assertEquals(listOf("/story/400000001"), part.novels.map { it.url })
        assertEquals(emptyList<SNovel>(), writer.novels)
        assertEquals(listOf("/api/v3/stories/400000001?$DETAILS", "/500000001", "/api/v3/stories/400000001?$DETAILS"),
            site.paths)
    }

    @Test
    fun aPartWhosePageNamesNoStoryOpensNothing() = runTest {
        val site = SiteStub { SiteAnswer(partPage(next = null)) }

        val part = source(site).getSearchNovel(1, "https://www.wattpad.com/500000005-synthetic", FilterList())

        assertEquals(emptyList<SNovel>(), part.novels)
        assertEquals(listOf("/500000005"), site.paths)
    }

    @Test
    fun aStoryTheSiteNoLongerHasFailsWithItsAnswer() = runTest {
        val site = SiteStub { SiteAnswer("""{"error_type":"Error"}""", code = 400) }

        val failure = runCatching { source(site).getNovelDetails(SNovel(url = "/story/9", title = "")) }

        assertEquals(400, (failure.exceptionOrNull() as? HttpException)?.code)
    }

    @Test
    fun theTextOfAPartIsTheParagraphsOfItsReadingPanel() = runTest {
        val site = SiteStub(::recordedSite)

        val text = source(site).getChapterText(SChapter(url = "/500000001", name = "Synthetic part 1"))

        assertEquals(listOf("/500000001"), site.paths)
        assertEquals(
            listOf(
                "A synthetic heading",
                "The first synthetic paragraph of the part, long enough to read as a line of a story.",
                "'A thought in italics,' the second paragraph says, \"with quotes\" & an ampersand.",
                "--------------------------",
                "The last synthetic paragraph, which ends the part.",
            ),
            text.lines(),
        )
    }

    @Test
    fun aPartOfSeveralPagesIsReadPageAfterPage() = runTest {
        val site = SiteStub(::recordedSite)

        val text = source(site).getChapterText(SChapter(url = "/500000002", name = "Synthetic part 2"))

        assertEquals(listOf("/500000002", SECOND_PAGE), site.paths)
        assertEquals(
            listOf(
                "Page one opens the synthetic part.",
                "Page one goes on for a second paragraph.",
                "Page two follows the first page.",
                "Page two closes the synthetic part.",
            ),
            text.lines(),
        )
    }

    @Test
    fun aPartWhosePageSaysHowManyPagesItHasAsksForThemAllAtOnceAndKeepsTheirOrder() = runTest {
        val bothAsked = CountDownLatch(2)
        val together = AtomicBoolean(true)
        val site = SiteStub { request ->
            val number = request.url.pathSegments.takeIf { "page" in it }?.last()?.toInt() ?: 1

            if (number > 1) {
                bothAsked.countDown()

                if (!bothAsked.await(TOGETHER_SECONDS, TimeUnit.SECONDS)) together.set(false)
            }

            val page = partPage(next = pageOf(number + 1).takeIf { number < 3 }, text = "Synthetic page $number.")

            SiteAnswer(if (number == 1) page.replace("</body>", prefetched(pages = 3) + "</body>") else page)
        }

        val text = source(site).getChapterText(SChapter(url = "/500000005", name = ""))

        assertEquals(listOf("Synthetic page 1.", "Synthetic page 2.", "Synthetic page 3."), text.lines())
        assertEquals(3, site.paths.size)
        assertTrue(together.get())
    }

    @Test
    fun aPartLongerThanItsPageSaysGoesOnPageAfterPageFromItsLastPage() = runTest {
        val site = SiteStub { request ->
            val number = request.url.pathSegments.takeIf { "page" in it }?.last()?.toInt() ?: 1
            val page = partPage(next = pageOf(number + 1).takeIf { number < 3 }, text = "Synthetic page $number.")

            SiteAnswer(if (number == 1) page.replace("</body>", prefetched(pages = 2) + "</body>") else page)
        }

        val text = source(site).getChapterText(SChapter(url = "/500000005", name = ""))

        assertEquals(listOf("Synthetic page 1.", "Synthetic page 2.", "Synthetic page 3."), text.lines())
    }

    @Test
    fun aPartWhosePageSaysItHasOnePageYetLinksToASecondFollowsItsLinks() = runTest {
        val site = SiteStub { request ->
            val number = request.url.pathSegments.takeIf { "page" in it }?.last()?.toInt() ?: 1
            val page = partPage(next = pageOf(number + 1).takeIf { number < 3 }, text = "Synthetic page $number.")

            SiteAnswer(if (number == 1) page.replace("</body>", prefetched(pages = 1) + "</body>") else page)
        }

        val text = source(site).getChapterText(SChapter(url = "/500000005", name = ""))

        assertEquals(listOf("Synthetic page 1.", "Synthetic page 2.", "Synthetic page 3."), text.lines())
        assertEquals(listOf("/500000005", "/500000005-synthetic/page/2", "/500000005-synthetic/page/3"), site.paths)
    }

    @Test
    fun aPartSoldForCoinsFailsAsLockedWithoutReadingItsOtherPages() = runTest {
        val site = SiteStub(::recordedSite)

        val failure = runCatching { source(site).getChapterText(SChapter(url = "/500000004", name = "")) }
        val locked = failure.exceptionOrNull() as? ChapterTextException.Locked

        assertEquals("https://www.wattpad.com/500000004", locked?.url)
        assertEquals(listOf("/500000004"), site.paths)
    }

    @Test
    fun aFirstPageWithoutTheReadingPanelFailsAsMissingWithoutReadingTheNextPages() = runTest {
        val site = SiteStub { SiteAnswer(partPage(next = pageOf(2), text = null)) }

        val failure = runCatching { source(site).getChapterText(SChapter(url = "/500000005", name = "")) }

        assertTrue(failure.exceptionOrNull() is ChapterTextException.Missing)
        assertEquals(listOf("/500000005"), site.paths)
    }

    @Test
    fun aLaterPageWithoutTheReadingPanelFailsAsAChangedPage() = runTest {
        val site = SiteStub { request ->
            val second = request.url.encodedPath == pageOf(2).toHttpUrl().encodedPath

            SiteAnswer(if (second) partPage(next = pageOf(3), text = null) else partPage(next = pageOf(2)))
        }

        val failure = runCatching { source(site).getChapterText(SChapter(url = "/500000005", name = "")) }

        assertEquals("text of the part", (failure.exceptionOrNull() as? PageChangedException)?.what)
        assertEquals(2, site.paths.size)
    }

    @Test
    fun aPageThatLinksBackToAPageReadFailsAsAChangedPageWithoutReadingItAgain() = runTest {
        val site = SiteStub { SiteAnswer(partPage(next = pageOf(2))) }

        val failure = runCatching { source(site).getChapterText(SChapter(url = "/500000005", name = "")) }

        assertEquals("last page of the part", (failure.exceptionOrNull() as? PageChangedException)?.what)
        assertEquals(listOf("/500000005", pageOf(2).toHttpUrl().encodedPath), site.paths)
    }

    @Test
    fun aPartThatGoesOnPastTheFiftyPagesItIsReadInFails() = runTest {
        val site = SiteStub { request ->
            val number = request.url.pathSegments.takeIf { "page" in it }?.last()?.toInt() ?: 1

            SiteAnswer(partPage(next = pageOf(number + 1)))
        }

        val failure = runCatching { source(site).getChapterText(SChapter(url = "/500000005", name = "")) }

        assertEquals("last page of the part", (failure.exceptionOrNull() as? PageChangedException)?.what)
        assertEquals(MAX_PART_PAGES, site.paths.size)
    }

    @Test
    fun aPartWithoutParagraphsFailsAsMissing() = runTest {
        val empty = """<html><body><div class="panel panel-reading"><pre> </pre></div></body></html>"""
        val site = SiteStub { SiteAnswer(empty) }

        val failure = runCatching { source(site).getChapterText(SChapter(url = "/500000005", name = "")) }

        assertTrue(failure.exceptionOrNull() is ChapterTextException.Missing)
    }

    @Test
    fun theRateLimitHoldsTheHostOfTheSiteAndSparesTheHostOfItsCovers() = LoopbackSite().use { site ->
        val filters = FilterDataCache(File(folder.root, "filters.json"), CoroutineScope(Job()))
        val source = WattpadSource(WATTPAD.copy(baseUrl = site.address("www.wattpad.test")), site.client, filters)

        assertTrue(site.twoCalls(source.client, "www.wattpad.test", "/api/v3/stories") >= 500.milliseconds)
        assertTrue(site.twoCalls(source.client, "img.wattpad.test", "/cover/1-256-k1.jpg") < 400.milliseconds)
    }

    @Test
    fun theSourceKeepsToARateLimitAndToTheLanguageOfItsSite() {
        val source = source(SiteStub(::recordedSite), language = "fr")
        val search = "https://www.wattpad.com/api/v3/stories?query=amour".toHttpUrl()

        assertTrue(source.client.networkInterceptors.any { it is RateLimitInterceptor })
        assertEquals(listOf(RateLimit(2, 1.seconds), RateLimit(1, 500.milliseconds)), source.hostBudgets)
        assertEquals(listOf("2"), source.client.cookieJar.loadForRequest(search).map { it.value })
    }
}
