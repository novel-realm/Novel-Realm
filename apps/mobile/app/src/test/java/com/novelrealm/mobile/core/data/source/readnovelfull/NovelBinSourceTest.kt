package com.novelrealm.mobile.core.data.source.readnovelfull

import com.novelrealm.mobile.core.data.source.LoopbackSite
import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.behaviour.isLocked
import com.novelrealm.mobile.core.data.source.behaviour.markedLocked
import com.novelrealm.mobile.core.data.source.catalogue.ChapterTextException
import com.novelrealm.mobile.core.data.source.catalogue.getChapterList
import com.novelrealm.mobile.core.data.source.catalogue.getNovelDetails
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.http.RateLimitInterceptor
import com.novelrealm.mobile.core.data.source.index.ExtensionDecoder
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.recorded
import com.novelrealm.mobile.core.data.source.registry.SourceFactory
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.sitenetwork.ratelimit.RateLimit
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The site file of the repository, from `apps/mobile/app`, where Gradle runs the unit tests. */
private val SITE_FILE = File("../../../extensions/sites/en/novelbin.json")

private const val SLUG = "the-lantern-ledger"
private const val NOVEL = "/b/$SLUG"
private const val CHAPTER = "$NOVEL/chapter-1"
private const val FIRST_PARAGRAPH =
    "Rain moved across the harbor in long grey sheets, and the bell on the pier rang once."

private val NOVELBIN = SiteDefinition(
    schema = 1,
    revision = 1,
    minAppEngine = 1,
    key = "novelbin",
    name = "NovelBin",
    language = "en",
    baseUrl = "https://novelbin.com",
    kotlin = "NovelBin",
)

/** novelbin.com as recorded under src/test/resources/extensions/novelbin, its texts synthetic. */
private fun recordedSite(request: Request): SiteAnswer? = when (request.url.encodedPath) {
    "/sort/top-view-novel", "/sort/latest" -> SiteAnswer(recorded("novelbin/popular.html"))
    "/search" -> SiteAnswer(recorded("novelbin/search.html"))
    NOVEL -> SiteAnswer(recorded("novelbin/novel.html"))
    "/ajax/chapter-archive" -> SiteAnswer(recorded("novelbin/chapter-archive.html"))
    CHAPTER -> SiteAnswer(recorded("novelbin/chapter.html"))
    else -> null
}

/** The recorded chapter with [change] made to its page, as the site's reader script describes the other cases. */
private fun chapterPage(change: (String) -> String): (Request) -> SiteAnswer? =
    { SiteAnswer(change(recorded("novelbin/chapter.html"))) }

class NovelBinSourceTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val filterScope = CoroutineScope(Job())

    private fun source(site: SiteStub, definition: SiteDefinition = NOVELBIN) =
        NovelBinSource(definition, site.client, FilterDataCache(File(folder.root, "novelbin.json"), filterScope))

    @Test
    fun thePopularNovelsAreTheListingOfTheMostReadWithTheirFullCoversOnTheLiveHost() = runTest {
        val site = SiteStub(::recordedSite)

        val page = source(site).getPopularNovel(2)

        assertEquals(listOf("/sort/top-view-novel?page=2"), site.paths)
        assertEquals(20, page.novels.size)
        assertEquals("/b/the-copper-lantern", page.novels.first().url)
        assertEquals("The Copper Lantern", page.novels.first().title)
        assertEquals("https://images.nbreader.com/novel/the-copper-lantern.jpg", page.novels.first().thumbnailUrl)
        assertTrue(page.hasNextPage)
    }

    @Test
    fun aRowThatNamesItsNovelAtTheOtherAddressOfTheSiteGivesTheOneAddressOfTheNovel() = runTest {
        val listing = recorded("novelbin/popular.html")
        val renamed = listing.replace("novelbin.com/b/the-copper-lantern\"", "novelbin.com/book/the-copper-lantern\"")

        val page = source(SiteStub { SiteAnswer(renamed) }).getPopularNovel(1)

        assertTrue(renamed != listing)
        assertEquals("/b/the-copper-lantern", page.novels.first().url)
        assertEquals(source(SiteStub { SiteAnswer(listing) }).getPopularNovel(1).novels, page.novels)
    }

    @Test
    fun aCoverSavedAtTheDeadHostOfImagesIsReadAtItsSisterHost() {
        val source = source(SiteStub(::recordedSite))

        val stored = source.imageUrl("https://images.novelbin.com/novel/$SLUG.jpg?v=2".toHttpUrl())
        val other = source.imageUrl("https://novelbin.com/img/logo.png".toHttpUrl())

        assertEquals("https://images.nbreader.com/novel/$SLUG.jpg?v=2", stored.toString())
        assertEquals("https://novelbin.com/img/logo.png", other.toString())
    }

    @Test
    fun theLatestUpdatesAreTheListingOfTheLastUpdated() = runTest {
        val site = SiteStub(::recordedSite)

        source(site).getLatestUpdates(1)

        assertEquals(listOf("/sort/latest"), site.paths)
    }

    @Test
    fun aSearchReadsTheResultsWithoutTheRowsOfTheAdvancedForm() = runTest {
        val site = SiteStub(::recordedSite)

        val page = source(site).getSearchNovel(1, "dragon", FilterList())

        assertEquals(listOf("/search?keyword=dragon"), site.paths)
        assertEquals(20, page.novels.size)
        assertEquals("/b/the-salt-lantern", page.novels.first().url)
        assertTrue(page.hasNextPage)
    }

    @Test
    fun theFiltersOfTheSourceAreThoseOfTheSiteWithoutAFetch() = runTest {
        val site = SiteStub(::recordedSite)

        val filters = source(site).getFilterList()

        assertEquals(4, filters.size)
        assertEquals(51, filters.filterIsInstance<GenresFilter>().single().state.size)
        assertTrue(site.paths.isEmpty())
    }

    @Test
    fun theDetailsNameTheAuthorTheGenresTheStatusAndTheOtherTitles() = runTest {
        val site = SiteStub(::recordedSite)

        val novel = source(site).getNovelDetails(SNovel(url = NOVEL, title = "Listed title"))

        assertEquals(listOf(NOVEL), site.paths)
        assertEquals("The Lantern Ledger", novel.title)
        assertEquals("Rowan Vale", novel.author)
        assertEquals(listOf("Horror", "Mature", "Mystery", "Psychological", "Supernatural"), novel.genres)
        assertEquals(SNovel.Status.COMPLETED, novel.status)
        assertEquals(listOf("The Second Ledger", "灯笼之书"), novel.altTitles)
        assertEquals("https://images.nbreader.com/novel/$SLUG.jpg", novel.thumbnailUrl)
        assertTrue(novel.initialized)
    }

    @Test
    fun theChapterListIsTheWholeArchiveNewestFirstWithoutReadingThePageOfTheNovel() = runTest {
        val site = SiteStub(::recordedSite)

        val chapters = source(site).getChapterList(SNovel(url = NOVEL, title = ""))

        assertEquals(listOf("/ajax/chapter-archive?novelId=$SLUG"), site.paths)
        assertEquals("XMLHttpRequest", site.requests.single().header("X-Requested-With"))
        assertEquals(139, chapters.size)
        assertEquals("$NOVEL/chapter-136", chapters.first().url)
        assertEquals("$NOVEL/prologue", chapters.last().url)
        assertEquals(listOf(136f, 135.5f, 135f), chapters.take(3).map { it.chapterNumber })
        assertFalse(chapters.any { it.isLocked })
    }

    @Test
    fun aChapterSoldForCoinsIsListedLocked() = runTest {
        val title = """<span class="nchr-text chapter-title">Chapter 136</span>"""
        val badge = """<span class="chapter-tier-badge chapter-tier-badge--premium">Premium</span>"""
        val archive = recorded("novelbin/chapter-archive.html").replace(title, title + badge)
        val site = SiteStub { SiteAnswer(archive) }

        val chapters = source(site).getChapterList(SNovel(url = NOVEL, title = ""))

        assertEquals(listOf(true, false), chapters.take(2).map { it.isLocked })
    }

    @Test
    fun theTextOfAChapterIsItsParagraphsWithoutTheAdSlots() = runTest {
        val classSlot = """<div class="js-ad-slot">Advertisement one</div>"""
        val dataSlot = """<div data-ad-slot="chapter-middle">Advertisement two</div>"""
        val site = SiteStub(chapterPage { it.replace("<hr>", "$classSlot$dataSlot<hr>") })

        val text = source(site).getChapterText(SChapter(url = CHAPTER, name = "Chapter 1"))
        val paragraphs = text.lines()

        assertEquals(listOf(CHAPTER), site.paths)
        assertEquals(48, paragraphs.size)
        assertEquals(FIRST_PARAGRAPH, paragraphs.first())
        assertFalse(text.contains("Advertisement"))
    }

    @Test
    fun aChapterListedLockedFailsAsLockedWithoutARequest() = runTest {
        val site = SiteStub(::recordedSite)

        val failure = runCatching { source(site).getChapterText(SChapter(url = CHAPTER, name = "").markedLocked()) }

        assertTrue(failure.exceptionOrNull() is ChapterTextException.Locked)
        assertTrue(site.paths.isEmpty())
    }

    @Test
    fun aChapterWhosePageAsksToBuyItFailsAsLocked() = runTest {
        val site = SiteStub(chapterPage { it.replace("need_buy_chapter: false", "need_buy_chapter: true") })

        val failure = runCatching { source(site).getChapterText(SChapter(url = CHAPTER, name = "")) }
        val locked = failure.exceptionOrNull() as? ChapterTextException.Locked

        assertEquals("https://novelbin.com$CHAPTER", locked?.url)
    }

    @Test
    fun aChapterWithTheBuyButtonFailsAsLocked() = runTest {
        val button = """<div id="chr-content"><button id="btn-buy-chapter">Unlock</button>"""
        val site = SiteStub(chapterPage { it.replaceFirst(Regex("""<div id="chr-content"[^>]*>"""), button) })

        val failure = runCatching { source(site).getChapterText(SChapter(url = CHAPTER, name = "")) }

        assertTrue(failure.exceptionOrNull() is ChapterTextException.Locked)
    }

    @Test
    fun aChapterWithoutItsTextFailsAsTooShort() = runTest {
        val withoutText = chapterPage { it.replace(Regex("""<p>[^<]*</p>"""), "").replace("<hr>", "<p>Short</p>") }
        val site = SiteStub(withoutText)

        val failure = runCatching { source(site).getChapterText(SChapter(url = CHAPTER, name = "")) }

        assertTrue(failure.exceptionOrNull() is ChapterTextException.TooShort)
    }

    @Test
    fun anAddressOfTheSitePastedInTheSearchOpensItsNovel() = runTest {
        val site = SiteStub(::recordedSite)

        val page = source(site).getSearchNovel(1, "https://novelbin.com$CHAPTER", FilterList())

        assertEquals(listOf(NOVEL), site.paths)
        assertEquals(listOf(NOVEL), page.novels.map { it.url })
        assertEquals("The Lantern Ledger", page.novels.single().title)
    }

    @Test
    fun theOtherAddressOfANovelPastedInTheSearchOpensTheSameNovel() = runTest {
        val site = SiteStub(::recordedSite)

        val page = source(site).getSearchNovel(1, "https://novelbin.com/book/$SLUG", FilterList())

        assertEquals(listOf(NOVEL), site.paths)
        assertEquals(listOf(NOVEL), page.novels.map { it.url })
    }

    @Test
    fun anAddressOfAnotherSiteOpensNothing() = runTest {
        val site = SiteStub(::recordedSite)

        val page = source(site).getSearchNovel(1, "https://example.org$NOVEL", FilterList())

        assertTrue(page.novels.isEmpty())
        assertTrue(site.paths.isEmpty())
    }

    @Test
    fun theSiteFileAddsItsOwnCleanupToTheText() = runTest {
        val overrides = """{"content":{"cleanup":{"promotionalPatterns":{"add":["(?i)find this novel at \\S+"]}}}}"""
        val site = SiteStub(chapterPage { it.replace("<hr>", "<p>Find this novel at lantern.example</p><hr>") })
        val definition = NOVELBIN.copy(overrides = Json.parseToJsonElement(overrides).jsonObject)

        val text = source(site, definition).getChapterText(SChapter(url = CHAPTER, name = ""))

        assertEquals(48, text.lines().size)
        assertFalse(text.contains("lantern.example"))
    }

    @Test
    fun aSearchWaitsItsOwnIntervalAndEveryOtherRequestTheSitesPaceOfTwoASecond() = runTest {
        val site = SiteStub(::recordedSite)
        val source = source(site)

        source.getSearchNovel(1, "dragon", FilterList())
        source.getPopularNovel(1)
        source.getChapterList(SNovel(url = NOVEL, title = ""))

        val limiter = source.client.networkInterceptors.filterIsInstance<RateLimitInterceptor>().single()
        val windows = site.requests.map { limiter.ruleFor(it.url)?.window }
        val paces = windows.map { window -> window?.let { it.permits to it.period } }

        assertEquals(listOf(1 to 3400.milliseconds, 2 to 1.seconds, 2 to 1.seconds), paces)
        assertEquals(listOf(RateLimit(2, 1.seconds)), source.hostBudgets)
    }

    @Test
    fun theRateLimitHoldsTheHostOfTheSiteAndSparesTheHostOfItsCovers() = LoopbackSite().use { site ->
        val filters = FilterDataCache(File(folder.root, "filters.json"), filterScope)
        val source = NovelBinSource(NOVELBIN.copy(baseUrl = site.address("novelbin.test")), site.client, filters)

        assertTrue(site.calls(3, source.client, "novelbin.test", "/sort/latest") >= 1.seconds)
        assertTrue(site.calls(3, source.client, "images.nbreader.test", "/novel/a.jpg") < 400.milliseconds)
    }

    @Test
    fun theSiteFileOfTheRepositoryBuildsThisSource() {
        val site = ExtensionDecoder.site(SITE_FILE.readBytes())
        val factory = SourceFactory(SiteStub(::recordedSite).client, folder.root, filterScope)

        val source = factory.create(site, themes = emptyList())

        assertTrue(source is NovelBinSource)
        assertEquals("https://novelbin.com", (source as? NovelBinSource)?.baseUrl)
    }
}
