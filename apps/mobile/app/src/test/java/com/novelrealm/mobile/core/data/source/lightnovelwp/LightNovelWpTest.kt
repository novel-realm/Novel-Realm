package com.novelrealm.mobile.core.data.source.lightnovelwp

import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.behaviour.isLocked
import com.novelrealm.mobile.core.data.source.catalogue.ChapterTextException
import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.data.source.filter.FilterLabel
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.filter.FilterOption
import com.novelrealm.mobile.core.data.source.filterCacheIn
import com.novelrealm.mobile.core.data.source.filterFileIn
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.recorded
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.data.source.theme.ThemeSettings
import com.novelrealm.mobile.core.data.source.themeSettingsOf
import com.novelrealm.mobile.core.data.source.themedSite
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.nodes.Document
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val BASE_URL = "https://lnwp.test"
private const val NOVEL = "/series/the-copper-orchard/"

private val ORCHARD = SNovel(url = NOVEL, title = "The Copper Orchard")

/** A post of the site that is no series, with the entry title every post of the theme has. */
private const val NEWS = """<article><h1 class="entry-title">Site news</h1><div class="entry-content"><p>We moved.</p>
    </div></article>"""

private fun recordedSite(request: Request): SiteAnswer? = when (request.url.encodedPath) {
    NOVEL -> SiteAnswer(recorded("lightnovelwp/novel.html"))
    "/the-copper-orchard-chapter-1/" -> SiteAnswer(recorded("lightnovelwp/chapter.html"))
    "/the-copper-orchard-chapter-9/" -> SiteAnswer("""<div class="epcontent"><p>Unlock with coins.</p></div>""")
    "/series/", "/", "/page/2/" -> SiteAnswer(recorded("lightnovelwp/series.html"))
    "/news/" -> SiteAnswer(NEWS)
    else -> null
}

class LightNovelWpTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val stub = SiteStub(::recordedSite)

    private fun source(overrides: String = "{}"): LightNovelWp {
        val settings = themeSettingsOf(themedSite("lightnovelwp", BASE_URL, overrides))

        return LightNovelWp(settings, stub.client, filterCacheIn(folder.root))
    }

    @Test
    fun thePopularNovelsAreTheSeriesPageInItsPopularOrder() = runTest {
        val page = source().getPopularNovel(2)

        assertEquals(listOf("/series/?page=2&order=popular"), stub.paths)
        assertEquals(listOf("The Copper Orchard", "Glass River"), page.novels.map { it.title })
        assertTrue(page.hasNextPage)
    }

    @Test
    fun theLatestNovelsAreTheSeriesPageInTheOrderOfTheirUpdates() = runTest {
        source().getLatestUpdates(1)

        assertEquals(listOf("/series/?order=update"), stub.paths)
    }

    @Test
    fun aSearchGoesToTheSearchOfWordPress() = runTest {
        val page = source().getSearchNovel(2, " copper ", FilterList())

        assertEquals(listOf("/page/2/?s=copper"), stub.paths)
        assertEquals(2, page.novels.size)
    }

    @Test
    fun aSearchWithoutWordsFiltersTheSeriesPage() = runTest {
        val source = source("""{"catalogue": {"fetchFilters": false}}""")
        val filters = source.getFilterList()

        filters.filterIsInstance<StatusFilter>().single().state = 3
        source.getSearchNovel(1, "", filters)

        assertEquals(listOf("/series/?status=completed"), stub.paths)
    }

    @Test
    fun theTypesKeptByTheSourceJoinItsFilters() = runTest {
        val types = listOf(FilterOption("Web Novel", "web-novel"))

        filterFileIn(folder.root).writeText(LightNovelWpFilterData(types = types).toJson().toString())

        val names = source().getFilterList().map { it.name }

        assertTrue(FilterLabel.TYPE.key in names)
    }

    @Test
    fun theFiltersAreFetchedFromTheSeriesPage() = runTest {
        val fetches = CoroutineScope(Job())
        val settings = themeSettingsOf(themedSite("lightnovelwp", BASE_URL))
        val source = LightNovelWp(settings, stub.client, filterCacheIn(folder.root, fetches))

        source.getFilterList()
        fetches.coroutineContext.job.children.toList().joinAll()

        val genres = source.getFilterList().filterIsInstance<GenreList>().single()

        assertEquals(listOf("Action", "Slice of Life", "Drama"), genres.state.map { it.name })
        assertEquals(listOf("/series/"), stub.paths)
    }

    @Test
    fun theDetailsAndTheChaptersComeFromOneRequest() = runTest {
        val update = source().getNovelUpdate(ORCHARD, emptyList(), fetchDetails = true, fetchChapters = true)

        assertEquals("Rowan Vale", update.novel().author)
        assertEquals(4, update.chapters().size)
        assertEquals(listOf(NOVEL), stub.paths)
    }

    @Test
    fun theAddressOfANovelOpensIt() = runTest {
        val page = source().getSearchNovel(1, "$BASE_URL$NOVEL", FilterList())

        assertEquals(listOf(NOVEL), page.novels.map { it.url })
    }

    @Test
    fun theTextOfAChapterIsItsParagraphsWithoutAds() = runTest {
        val text = source().getChapterText(SChapter(url = "/the-copper-orchard-chapter-1/", name = "Seed"))

        assertEquals(3, text.lines().size)
        assertTrue(text.startsWith("The apprentice pressed her palm"))
    }

    @Test
    fun aPaidChapterFailsWithoutARequest() = runTest {
        val source = source()
        val update = source.getNovelUpdate(ORCHARD, emptyList(), fetchDetails = false, fetchChapters = true)
        val paid = update.chapters().first { it.isLocked }

        val error = runCatching { source.getChapterText(paid) }.exceptionOrNull()

        assertTrue(error is ChapterTextException.Locked)
        assertEquals(listOf(NOVEL), stub.paths)
    }

    @Test
    fun aChapterTooShortIsNoChapter() = runTest {
        val chapter = SChapter(url = "/the-copper-orchard-chapter-9/", name = "9")

        val error = runCatching { source().getChapterText(chapter) }.exceptionOrNull()

        assertTrue(error is ChapterTextException.TooShort)
    }

    // A chapter post has an entry title like every post of the theme: its link to its series opens the novel.
    @Test
    fun theAddressOfAChapterOpensItsNovel() = runTest {
        val page = source().getSearchNovel(1, "$BASE_URL/the-copper-orchard-chapter-1/?utm=x#top", FilterList())

        assertEquals(listOf("The Copper Orchard"), page.novels.map { it.title })
        assertEquals(listOf(NOVEL), page.novels.map { it.url })
        assertEquals(listOf("/the-copper-orchard-chapter-1/", NOVEL), stub.paths)
    }

    @Test
    fun theAddressOfAPostThatIsNoSeriesOpensNothing() = runTest {
        val page = source().getSearchNovel(1, "$BASE_URL/news/", FilterList())

        assertEquals(emptyList<SNovel>(), page.novels)
    }

    // A login wall or a changed page answered with a 200 must not read as a novel without chapters.
    @Test
    fun theChaptersOfAPageThatIsNoLongerTheNovelFail() = runTest {
        val moved = ORCHARD.copy(url = "/news/")

        val error = runCatching { source().getNovelUpdate(moved, emptyList(), false, fetchChapters = true) }
            .exceptionOrNull()

        assertTrue(error is PageChangedException)
    }

    // keiyoushi's site class of a theme: it overrides one hook and keeps the rest of its engine.
    @Test
    fun aSiteClassOfTheThemeChangesOnlyTheHooksItOverrides() = runTest {
        val settings = themeSettingsOf(themedSite("lightnovelwp", BASE_URL))
        val shifted = ShiftedLightNovelWp(settings, stub.client, filterCacheIn(folder.root))

        val text = shifted.getChapterText(SChapter(url = "/the-copper-orchard-chapter-1/", name = "Seed"))
        val update = shifted.getNovelUpdate(ORCHARD, emptyList(), fetchDetails = true, fetchChapters = true)

        assertTrue(text.startsWith("Uif bqqsfoujdf"))
        assertEquals("Rowan Vale", update.novel().author)
        assertEquals(4, update.chapters().size)
    }
}

/** A site whose chapters are written one letter further in the alphabet, a Caesar shift its class reverses. */
private class ShiftedLightNovelWp(settings: ThemeSettings, network: OkHttpClient, cache: FilterDataCache) :
    LightNovelWp(settings, network, cache) {

    override fun chapterTextParse(document: Document, url: String): String =
        super.chapterTextParse(document, url).map { if (it.isLetter() && it != 'z' && it != 'Z') it + 1 else it }
            .joinToString("")
}
