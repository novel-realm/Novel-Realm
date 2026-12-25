package com.novelrealm.mobile.core.data.source.madara

import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.filterCacheIn
import com.novelrealm.mobile.core.data.source.filterFileIn
import com.novelrealm.mobile.core.data.source.recorded
import com.novelrealm.mobile.core.data.source.themeSettingsOf
import com.novelrealm.mobile.core.data.source.themedSite
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.test.runTest
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val BASE_URL = "https://madara.test"
private const val HTML = """{"catalogue": {"mode": "html"}, "site": {"sendViewCount": false}}"""

private val GENRES = listOf(SiteGenre("Fantasy", "fantasy", "/manga-genre/fantasy/"))

/** The home page of the site, whose cards link to its novels under /novels/. */
private const val HOME = """
    <div class="page-item-detail">
      <div class="post-title"><a href="/novels/one/">One</a></div>
    </div>
"""

/** The site: its home page, its search page with its own cards, and its archive at any other address. */
private fun recordedSite(request: Request): SiteAnswer = when {
    request.url.queryParameter("post_type") == "wp-manga" -> SiteAnswer(recorded("madara/search.html"))
    request.url.encodedPath == "/" -> SiteAnswer(HOME)
    else -> SiteAnswer(recorded("madara/archive.html"))
}

class MadaraNoAjaxTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val stub = SiteStub(::recordedSite)

    private fun source(overrides: String = HTML): MadaraNoAjax {
        val settings = themeSettingsOf(themedSite("madara", BASE_URL, overrides))

        return MadaraNoAjax(settings, stub.client, filterCacheIn(folder.root))
    }

    @Test
    fun thePopularNovelsAreTheArchiveByViews() = runTest {
        val page = source().getPopularNovel(2)

        assertEquals(listOf("/manga/page/2/?m_orderby=views"), stub.paths)
        assertEquals(listOf("A Quiet Harbour", "The Ninth Bell"), page.novels.map { it.title })
        assertTrue(page.hasNextPage)
    }

    @Test
    fun theLatestNovelsAreTheArchiveByLatest() = runTest {
        source().getLatestUpdates(1)

        assertEquals(listOf("/manga/?m_orderby=latest"), stub.paths)
    }

    @Test
    fun aSearchGoesToTheSearchPageOfWordPress() = runTest {
        val page = source().getSearchNovel(2, "lantern", FilterList())

        assertEquals(listOf("/page/2/?s=lantern&post_type=wp-manga"), stub.paths)
        assertEquals(listOf("/manga/the-lantern-keeper/"), page.novels.map { it.url })
    }

    @Test
    fun aSearchByWordsKeepsTheOrderChosen() = runTest {
        val source = source()
        val filters = source.getFilterList()

        filters.filterIsInstance<SortFilter>().single().state = 2
        source.getSearchNovel(1, "lantern", filters)

        // The filters also fetch the genres of the site in the background, before or after the search.
        assertEquals(listOf("/?s=lantern&post_type=wp-manga&m_orderby=alphabet"), stub.paths - "/manga/")
    }

    @Test
    fun aGenreChosenBrowsesTheArchiveOfTheGenre() = runTest {
        filterFileIn(folder.root).writeText(GENRES.toJson().toString())

        val source = source()
        val filters = source.getFilterList()

        filters.filterIsInstance<SingleGenreFilter>().single().state = 1
        filters.filterIsInstance<SortFilter>().single().state = 2
        source.getSearchNovel(1, "harbour", filters)

        assertEquals(listOf("/manga-genre/fantasy/?m_orderby=alphabet&s=harbour"), stub.paths)
    }

    @Test
    fun theGenresAreFetchedFromTheArchive() = runTest {
        val fetches = CoroutineScope(Job())
        val settings = themeSettingsOf(themedSite("madara", BASE_URL, HTML))
        val source = MadaraNoAjax(settings, stub.client, filterCacheIn(folder.root, fetches))

        source.getFilterList()
        fetches.coroutineContext.job.children.toList().joinAll()

        val genre = source.getFilterList().filterIsInstance<SingleGenreFilter>().single()

        assertEquals(listOf("Fantasy", "Mystery"), genre.values.drop(1))
        assertEquals(listOf("/manga/"), stub.paths)
    }

    @Test
    fun theArchiveIsFoundFromTheHomePageWhenTheSiteSaysSo() = runTest {
        val source = source("""{"catalogue": {"mode": "html"}, "site": {"archivePathFromHome": true}}""")

        source.getPopularNovel(1)
        source.getPopularNovel(1)

        assertEquals(listOf("/", "/novels/?m_orderby=views", "/novels/?m_orderby=views"), stub.paths)
    }
}
