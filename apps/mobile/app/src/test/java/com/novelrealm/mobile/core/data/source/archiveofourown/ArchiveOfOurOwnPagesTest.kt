package com.novelrealm.mobile.core.data.source.archiveofourown

import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.online.asJsoup
import com.novelrealm.mobile.core.data.source.recorded
import com.novelrealm.mobile.core.sitenetwork.sites.SiteException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val BASE_URL = "https://archiveofourown.org"
private const val SYNTAX_ERROR = "Your search failed because of a syntax error. Please try again."

/** The search page of the site without a work, as it renders one, after the [flash] it shows above. */
private fun searchAnswer(flash: String): String =
    """<div id="main" class="works-search region" role="main">$flash<div class="flash"></div>""" +
        """<h2 class="heading">Search Results</h2><p>No results found. You may want to edit your search to make it """ +
        """less specific.</p></div>"""

class ArchiveOfOurOwnPagesTest {

    @Test
    fun anAddressOfAWorkOrOfItsChaptersIsKeptAsThePathOfTheWork() {
        assertEquals("/works/42", workPathOf("$BASE_URL/works/42/chapters/7?view_adult=true"))
        assertEquals("/works/42", workPathOf("/works/42?view_full_work=true"))
        assertEquals("/works/42", workPathOf("$BASE_URL/collections/exchange2025/works/42/chapters/7"))
        assertNull(workPathOf("$BASE_URL/works/search?work_search[query]=tea"))
        assertNull(workPathOf("$BASE_URL/users/writer1/works"))
    }

    // A work posted anonymously links no author: the blurb only writes "by Anonymous" after the title.
    @Test
    fun anAnonymousWorkIsByAnonymous() {
        val blurb = recorded("archiveofourown/search.html")
            .replace("""<a rel="author" href="/users/writer2/pseuds/writer2">writer2</a>""", "")
            .replaceFirst(Regex("""(<a href="/works/7000038">Synthetic Work 3</a>\s*)by"""), "$1by Anonymous")

        val works = worksOf(blurb.asJsoup(BASE_URL)).novels

        assertEquals("Anonymous", works.last().author)
    }

    // The recipients of a gift follow its author in the heading: "by Anonymous for <a>recipient</a>".
    @Test
    fun anAnonymousGiftIsByAnonymousRatherThanForItsRecipient() {
        val blurb = recorded("archiveofourown/search.html")
            .replace("""<a rel="author" href="/users/writer2/pseuds/writer2">writer2</a>""", "")
            .replaceFirst(
                Regex("""(<a href="/works/7000038">Synthetic Work 3</a>\s*)by"""),
                """$1by Anonymous for <a href="/users/recipient1/gifts">recipient1</a>""",
            )

        val works = worksOf(blurb.asJsoup(BASE_URL)).novels

        assertEquals("Anonymous", works.last().author)
    }

    @Test
    fun aSearchWithoutAWorkIsAnEmptyLastPage() {
        val page = worksOf(searchAnswer(flash = "").asJsoup(BASE_URL))

        assertTrue(page.novels.isEmpty() && !page.hasNextPage)
    }

    // The site answers a search it cannot run with HTTP 200, its reason in the flash and no work.
    @Test
    fun aSearchTheSiteRefusesFailsWithItsReasonRatherThanAnEmptyPage() {
        val refused = searchAnswer("""<div class="flash error">$SYNTAX_ERROR</div>""")

        val failure = runCatching { worksOf(refused.asJsoup("$BASE_URL/works/search")) }.exceptionOrNull()

        assertTrue(failure is SiteException)
        assertEquals(SYNTAX_ERROR, failure?.message)
        assertEquals("$BASE_URL/works/search", (failure as? SiteException)?.url)
    }

    @Test
    fun aPageWithoutTheTitleOfAWorkHasChanged() {
        val changed = recorded("archiveofourown/oneshot.html").replace("title heading", "heading")

        val failure = runCatching { workOf(changed.asJsoup("$BASE_URL/works/7000029"), "/works/7000029") }

        assertEquals("work title", (failure.exceptionOrNull() as? PageChangedException)?.what)
    }

    @Test
    fun aChapterIndexWithoutRowsOrTitleHasChanged() {
        val failure = runCatching { chaptersOf("<div id=\"main\"></div>".asJsoup(BASE_URL), "/works/1") }

        assertEquals("chapter index", (failure.exceptionOrNull() as? PageChangedException)?.what)
    }

    // The title of the page alone must not turn a long work into a work of one chapter, nor a row that no longer reads
    // leave the list: the chapters missing from it would be dropped.
    @Test
    fun aChapterIndexTheSiteMovedOrARowOfWhichDoesNotReadHasChanged() {
        val index = recorded("archiveofourown/navigate.html")
        val changed = listOf(index.replace("chapter index", "chapter list"),
            index.replace("<li><a href=", "<li><a data-to="),
            index.replaceFirst("<li><a href=", "<li><a data-to="))

        val failures = changed.map { page ->
            runCatching { chaptersOf(page.asJsoup(BASE_URL), "/works/7000001") }.exceptionOrNull()
        }

        assertEquals(List(changed.size) { "chapter index" }, failures.map { (it as? PageChangedException)?.what })
    }

    @Test
    fun aWorkWhoseTotalIsUnknownIsOngoing() {
        val page = recorded("archiveofourown/oneshot.html").replace(">1/1<", ">1/?<")

        val work = workOf(page.asJsoup("$BASE_URL/works/7000029"), "/works/7000029")

        assertEquals(SNovel.Status.ONGOING, work.status)
        assertEquals(2, work.description?.split("\n\n")?.size)
    }
}
