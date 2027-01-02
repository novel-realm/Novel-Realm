package com.novelrealm.mobile.core.data.source.madara

import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.filter.FilterLabel
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.filterCacheIn
import com.novelrealm.mobile.core.data.source.filterFileIn
import com.novelrealm.mobile.core.data.source.http.RateLimitInterceptor
import com.novelrealm.mobile.core.data.source.recorded
import com.novelrealm.mobile.core.data.source.themeSettingsOf
import com.novelrealm.mobile.core.data.source.themedSite
import kotlinx.coroutines.test.runTest
import okhttp3.FormBody
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val BASE_URL = "https://madara.test"

private fun formOf(request: Request): Map<String, String> {
    val form = request.body as? FormBody ?: return emptyMap()

    return (0 until form.size).associate { form.name(it) to form.value(it) }
}

/** The site, its load-more answering every page, and its search by alternative title finding a third novel. */
private fun recordedSite(request: Request): SiteAnswer? = when {
    request.url.encodedPath != "/wp-admin/admin-ajax.php" -> null
    formOf(request).containsKey("vars[meta_query][alternative][key]") -> SiteAnswer(
        """<div class="page-item-detail" data-post-id="103"><div class="post-title"><h3>
        <a href="$BASE_URL/manga/lamp-warden/">Lamp Warden</a></h3></div></div>""" + recorded("madara/load-more.html"),
    )
    else -> SiteAnswer(recorded("madara/load-more.html"))
}

class MadaraTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val stub = SiteStub(::recordedSite)

    private fun source(overrides: String = """{"site": {"sendViewCount": false}}""") =
        Madara(themeSettingsOf(themedSite("madara", BASE_URL, overrides)), stub.client, filterCacheIn(folder.root))

    @Test
    fun thePopularNovelsAreTheMostViewedTextWorksOfLoadMore() = runTest {
        val page = source().getPopularNovel(2)
        val form = formOf(stub.requests.single())

        assertEquals(listOf("The Lantern Keeper", "Salt and Cinders"), page.novels.map { it.title })
        assertFalse(page.hasNextPage)
        assertEquals("madara_load_more", form["action"])
        assertEquals("1", form["page"])
        assertEquals("25", form["vars[posts_per_page]"])
        assertEquals("_wp_manga_chapter_type", form["vars[meta_query][0][key]"])
        assertEquals("text", form["vars[meta_query][0][value]"])
        assertEquals("_wp_manga_views", form["vars[meta_key]"])
        assertEquals("XMLHttpRequest", stub.requests.single().header("X-Requested-With"))
        assertEquals("$BASE_URL/", stub.requests.single().header("Referer"))
    }

    @Test
    fun theLatestNovelsAreSortedByTheirLastUpdate() = runTest {
        source().getLatestUpdates(1)

        assertEquals("_latest_update", formOf(stub.requests.single())["vars[meta_key]"])
    }

    @Test
    fun aFullPageMeansANextPage() = runTest {
        val page = source("""{"catalogue": {"pageSize": 2}}""").getPopularNovel(1)

        assertTrue(page.hasNextPage)
    }

    @Test
    fun aSearchLooksInTheTitlesAndTheAlternativeTitles() = runTest {
        val page = source().getSearchNovel(1, "lamp", FilterList())
        val forms = stub.requests.map(::formOf)

        assertEquals(
            listOf("/manga/lamp-warden/", "/manga/the-lantern-keeper/", "/manga/salt-and-cinders/").sorted(),
            page.novels.map { it.url }.sorted(),
        )

        assertEquals(2, forms.size)
        assertEquals(1, forms.count { it["vars[s]"] == "lamp" })
        assertEquals(1, forms.count { it["vars[meta_query][alternative][value]"] == "lamp" })
    }

    @Test
    fun aSiteMayLeaveTheAlternativeTitlesOutOfItsSearch() = runTest {
        source("""{"catalogue": {"searchByAltTitles": false}}""").getSearchNovel(1, "lamp", FilterList())

        assertEquals(1, stub.requests.size)
    }

    @Test
    fun aSearchWithoutWordsSendsTheFilters() = runTest {
        val source = source("""{"catalogue": {"filters": {"fetchGenres": false}}}""")
        val filters = source.getFilterList()

        filters.filterIsInstance<SortFilter>().single().state = 2
        source.getSearchNovel(1, "", filters)

        val form = formOf(stub.requests.single())

        assertEquals("post_title", form["vars[orderby]"])
        assertEquals(false, form.containsKey("vars[s]"))
    }

    @Test
    fun theGenresKeptByTheSourceJoinItsFilters() = runTest {
        val genres = listOf(SiteGenre("Fantasy", "fantasy", "/manga-genre/fantasy/"))

        filterFileIn(folder.root).writeText(genres.toJson().toString())

        val names = source().getFilterList().map { it.name }

        assertTrue(FilterLabel.GENRES.key in names)
        assertFalse(FilterLabel.FETCH_HINT.key in names)
    }

    @Test
    fun aSiteWithoutFiltersHasNone() = runTest {
        val source = source("""{"catalogue": {"filters": {"enabled": false, "fetchGenres": false}}}""")

        assertEquals(0, source.getFilterList().size)
    }

    @Test
    fun theHomeOfTheSourceIsItsMostViewedNovels() {
        assertEquals("$BASE_URL/manga/?m_orderby=views", source().getHomeUrl())
    }

    @Test
    fun theNetworkRulesOfTheSiteShapeItsClient() {
        val source = source("""{"network": {"rateLimit": [{"permits": 1}], "headers": {"Accept-Language": "fr"}}}""")

        assertEquals(1, source.client.networkInterceptors.count { it is RateLimitInterceptor })
        assertEquals("fr", source.headers["Accept-Language"])
    }
}
