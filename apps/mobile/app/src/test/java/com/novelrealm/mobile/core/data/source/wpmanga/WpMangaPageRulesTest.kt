package com.novelrealm.mobile.core.data.source.wpmanga

import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import kotlinx.coroutines.test.runTest
import okhttp3.Headers.Companion.headersOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val CHAPTER_URL = "https://madara.test/manga/the-lantern-keeper/chapter-1/"

class WpMangaPageRulesTest {

    @Test
    fun aChapterSplitAcrossPagesIsAskedAgainAsOne() = runTest {
        val stub = SiteStub { request ->
            if (request.url.queryParameter("style") == "list") {
                SiteAnswer("""<div class="reading-content"><p>Whole chapter</p></div>""")
            } else {
                SiteAnswer("""<div id="single-pager"></div><div class="reading-content"><p>Page 1</p></div>""")
            }
        }

        val page = stub.client.chapterPage(CHAPTER_URL, headersOf(), WpMangaPageRules())

        assertEquals("Whole chapter", page.text())
        assertEquals(
            listOf("/manga/the-lantern-keeper/chapter-1/", "/manga/the-lantern-keeper/chapter-1/?style=list"),
            stub.paths,
        )
    }

    @Test
    fun aChapterTheSiteStillSplitsIsRefusedRatherThanCutShort() = runTest {
        val stub = SiteStub { SiteAnswer("""<div id="single-pager"></div><p>Page 1</p>""") }

        val error = runCatching { stub.client.chapterPage(CHAPTER_URL, headersOf(), WpMangaPageRules()) }
            .exceptionOrNull()

        assertTrue(error is PageChangedException)
        assertEquals(2, stub.requests.size)
    }

    @Test
    fun aSiteThatSaysSoKeepsTheFirstPage() = runTest {
        val stub = SiteStub { SiteAnswer("""<div id="single-pager"></div><p>Page 1</p>""") }

        val page = stub.client.chapterPage(CHAPTER_URL, headersOf(), WpMangaPageRules(singlePagerToList = false))

        assertEquals("Page 1", page.text())
        assertEquals(1, stub.requests.size)
    }
}
