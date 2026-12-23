package com.novelrealm.mobile.core.data.source.wpmanga

import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.data.source.http.HttpException
import com.novelrealm.mobile.core.data.source.recorded
import com.novelrealm.mobile.core.data.source.theme.ChapterDateFormat
import com.novelrealm.mobile.core.data.source.theme.ChapterDateReader
import com.novelrealm.mobile.core.data.source.theme.RelativeDateWords
import com.novelrealm.mobile.core.sitenetwork.sites.CloudflareChallengeException
import com.novelrealm.mobile.core.sitenetwork.sites.SiteException
import kotlinx.coroutines.test.runTest
import okhttp3.FormBody
import okhttp3.Headers.Companion.headersOf
import okhttp3.Request
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val BASE_URL = "https://madara.test"
private const val NOVEL = "/manga/the-lantern-keeper/"

/** The most pages of chapters the list reads. */
private const val PAGE_CAP = 500

/** The page past which the stubs below answer 404, so that a list that reads on forever still ends. */
private const val NO_MORE = 600

private val ROWS =
    WpMangaChapterRows(WpMangaChapterRules(), ChapterDateReader(ChapterDateFormat(), RelativeDateWords()))

/** The fields of the form [request] sends, by name. */
private fun formOf(request: Request): Map<String, String> {
    val form = request.body as? FormBody ?: return emptyMap()

    return (0 until form.size).associate { form.name(it) to form.value(it) }
}

/** A page of chapter rows, one per number of [chapters]. */
private fun rows(vararg chapters: Int): String = chapters.joinToString("") {
    """<li class="wp-manga-chapter"><a href="$BASE_URL${NOVEL}chapter-$it/">Chapter $it</a></li>"""
}

class WpMangaChapterListTest {

    private fun listOn(stub: SiteStub) =
        WpMangaChapterList(stub.client, BASE_URL, headersOf("X-Requested-With", "XMLHttpRequest"), "t")

    @Test
    fun theAjaxModePostsToTheChaptersOfTheNovel() = runTest {
        val stub = SiteStub { SiteAnswer(recorded("madara/chapters.html")) }

        val chapters = listOn(stub).fetch(ChapterMode.AJAX, ChapterListQuery(NOVEL, null, null), ROWS::parse)

        assertEquals(listOf("Chapter 3", "Chapter 2", "Chapter 1"), chapters.map { it.name })
        assertEquals(listOf("${NOVEL}ajax/chapters/"), stub.paths)
        assertEquals("POST", stub.requests.single().method)
        assertEquals("XMLHttpRequest", stub.requests.single().header("X-Requested-With"))
    }

    @Test
    fun thePaginatedModeStopsAtAPageThatRepeatsTheLastOne() = runTest {
        val stub = SiteStub { request ->
            when (request.url.queryParameter("t")) {
                "1" -> SiteAnswer(rows(9, 8))
                "2" -> SiteAnswer(rows(7))
                else -> SiteAnswer(rows(7))
            }
        }

        val query = ChapterListQuery(NOVEL, null, null)

        val chapters = listOn(stub).fetch(ChapterMode.AJAX_PAGINATED, query, ROWS::parse)

        assertEquals(listOf("Chapter 9", "Chapter 8", "Chapter 7"), chapters.map { it.name })
        assertEquals(3, stub.requests.size)
    }

    // A site that ignores the page asked and answers its chapters in another order each time would be read forever.
    @Test
    fun thePaginatedModeStopsAtAPageWithoutANewChapter() = runTest {
        val stub = SiteStub { request ->
            val page = checkNotNull(request.url.queryParameter("t")).toInt()

            SiteAnswer(if (page % 2 == 0) rows(7, 9, 8) else rows(9, 8, 7)).takeIf { page <= NO_MORE }
        }

        val query = ChapterListQuery(NOVEL, null, null)

        val chapters = listOn(stub).fetch(ChapterMode.AJAX_PAGINATED, query, ROWS::parse)

        assertEquals(listOf("Chapter 9", "Chapter 8", "Chapter 7"), chapters.map { it.name })
        assertEquals(2, stub.requests.size)
    }

    @Test
    fun thePaginatedModeReadsNoMoreThanItsCapOfPages() = runTest {
        val stub = SiteStub { request ->
            val page = checkNotNull(request.url.queryParameter("t")).toInt()

            SiteAnswer(rows(page)).takeIf { page <= NO_MORE }
        }

        val query = ChapterListQuery(NOVEL, null, null)

        val chapters = listOn(stub).fetch(ChapterMode.AJAX_PAGINATED, query, ROWS::parse)

        assertEquals(PAGE_CAP, chapters.size)
        assertEquals(PAGE_CAP, stub.requests.size)
    }

    @Test
    fun thePaginatedModeStopsAtANotFoundPage() = runTest {
        val stub = SiteStub { request -> SiteAnswer(rows(2, 1)).takeIf { request.url.queryParameter("t") == "1" } }

        val query = ChapterListQuery(NOVEL, null, null)

        val chapters = listOn(stub).fetch(ChapterMode.AJAX_PAGINATED, query, ROWS::parse)

        assertEquals(2, chapters.size)
    }

    @Test
    fun thePaginatedModeTellsAChallengeFromAnOrdinaryError() = runTest {
        val server = mapOf("Server" to "cloudflare")
        val answers = listOf(SiteAnswer("", 403, server + ("cf-mitigated" to "challenge")), SiteAnswer("", 403, server))

        val query = ChapterListQuery(NOVEL, null, null)

        val failures = answers.map { answer ->
            runCatching { listOn(SiteStub { answer }).fetch(ChapterMode.AJAX_PAGINATED, query, ROWS::parse) }
                .exceptionOrNull()
        }

        assertTrue(failures.first() is CloudflareChallengeException)
        assertEquals(403, (failures.last() as? HttpException)?.code)
    }

    @Test
    fun theAdminAjaxModeSendsThePostIdOfTheNovel() = runTest {
        val stub = SiteStub { SiteAnswer(rows(1)) }

        listOn(stub).fetch(ChapterMode.ADMIN_AJAX, ChapterListQuery(NOVEL, "101", null), ROWS::parse)

        assertEquals("/wp-admin/admin-ajax.php", stub.requests.single().url.encodedPath)
        assertEquals(mapOf("action" to "manga_get_chapters", "manga" to "101"), formOf(stub.requests.single()))
    }

    @Test
    fun aModeThatNeedsThePostIdFailsWithoutIt() = runTest {
        val stub = SiteStub { SiteAnswer(rows(1)) }

        val error = runCatching {
            listOn(stub).fetch(ChapterMode.ADMIN_AJAX, ChapterListQuery(NOVEL, null, null), ROWS::parse)
        }.exceptionOrNull()

        assertTrue(error is PageChangedException)
        assertEquals(emptyList<String>(), stub.paths)
    }

    @Test
    fun theGetChaptersModeReadsTheHtmlOfItsJson() = runTest {
        val html = rows(2, 1).replace("\"", "\\\"").replace("/", "\\/")
        val stub = SiteStub { SiteAnswer("""{"success": true, "data": {"html": "$html"}}""") }

        val chapters = listOn(stub).fetch(
            ChapterMode.ADMIN_AJAX_GET_CHAPTERS,
            ChapterListQuery(NOVEL, "101", null),
            ROWS::parse,
        )

        assertEquals(listOf("${NOVEL}chapter-2/", "${NOVEL}chapter-1/"), chapters.map { it.url })
        assertEquals("wp-manga-get-chapters", formOf(stub.requests.single())["action"])
    }

    @Test
    fun theGetChaptersModeFailsWithTheMessageOfTheSite() = runTest {
        val stub = SiteStub { SiteAnswer("""{"success": false, "data": {"message": "Nonce expired"}}""") }

        val query = ChapterListQuery(NOVEL, "101", null)

        val error = runCatching { listOn(stub).fetch(ChapterMode.ADMIN_AJAX_GET_CHAPTERS, query, ROWS::parse) }
            .exceptionOrNull()

        assertTrue(error is SiteException)
        assertTrue(error?.message.orEmpty().contains("Nonce expired"))
    }

    @Test
    fun theIndexModeSendsTheSlugOfTheNovel() = runTest {
        val stub = SiteStub { SiteAnswer(rows(1)) }

        listOn(stub).fetch(ChapterMode.AJAX_QUERY, ChapterListQuery(NOVEL, null, null), ROWS::parse)

        assertEquals("/index.php", stub.requests.single().url.encodedPath)
        assertEquals("the-lantern-keeper", formOf(stub.requests.single())["manga-core"])
        assertEquals("get_chapters", formOf(stub.requests.single())["maction"])
    }

    @Test
    fun thePageModeReadsThePageOfTheNovelWithoutARequest() = runTest {
        val stub = SiteStub { null }
        val page = Jsoup.parse(recorded("madara/novel.html"), "$BASE_URL$NOVEL")

        val chapters = listOn(stub).fetch(ChapterMode.PAGE, ChapterListQuery(NOVEL, null, page), ROWS::parse)

        assertEquals(4, chapters.size)
        assertEquals(emptyList<String>(), stub.paths)
    }
}
