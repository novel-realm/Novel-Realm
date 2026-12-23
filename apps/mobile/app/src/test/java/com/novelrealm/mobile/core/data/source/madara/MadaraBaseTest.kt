package com.novelrealm.mobile.core.data.source.madara

import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.behaviour.isLocked
import com.novelrealm.mobile.core.data.source.behaviour.markedLocked
import com.novelrealm.mobile.core.data.source.catalogue.ChapterTextException
import com.novelrealm.mobile.core.data.source.catalogue.NoChaptersException
import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.data.source.catalogue.getChapterList
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.filterCacheIn
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.recorded
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.data.source.theme.ThemeSettings
import com.novelrealm.mobile.core.data.source.themeSettingsOf
import com.novelrealm.mobile.core.data.source.themedSite
import com.novelrealm.mobile.core.sitenetwork.sites.CloudflareChallengeException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.nodes.Element
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val BASE_URL = "https://madara.test"
private const val NOVEL = "/manga/the-lantern-keeper/"
private const val QUIET = """{"site": {"sendViewCount": false}}"""

private val LANTERN = SNovel(url = NOVEL, title = "The Lantern Keeper")

private val KEPT = LANTERN.copy(memo = JsonObject(mapOf("id" to JsonPrimitive("101"))))

private val TEXT = listOf(
    "The keeper climbed the forty steps of the tower before dawn, as she had done every morning since the last " +
        "ship left.",
    "At the top, the great lantern was already burning with a pale and steady light that she had not given it.",
    "She set down her oil can, sat on the cold stone and waited for the harbour to speak.",
    "Nothing moved on the water. Then, far out, a second light answered the first.",
).joinToString("\n")

/** The recorded site; the novel moved from [NOVEL] to /manga/lantern-keeper/, which its post id finds. */
private fun recordedSite(request: Request): SiteAnswer? = when (request.url.encodedPath) {
    NOVEL -> SiteAnswer(recorded("madara/novel.html"))
    "${NOVEL}ajax/chapters/" -> SiteAnswer(recorded("madara/chapters.html"))
    "${NOVEL}chapter-1/" -> SiteAnswer(recorded("madara/chapter.html"))
    "${NOVEL}chapter-4/" -> SiteAnswer(recorded("madara/chapter-locked.html"))
    "${NOVEL}chapter-5/" -> SiteAnswer(recorded("madara/chapter-short.html"))
    "/" -> SiteAnswer(recorded("madara/novel.html")).takeIf { request.url.queryParameter("p") == "101" }
    "/wp-admin/admin-ajax.php" -> SiteAnswer(recorded("madara/chapters.html"))
    "/manga/empty/" -> SiteAnswer(recorded("madara/novel.html").replace(NOVEL, "/manga/empty/"))
    "/manga/empty/ajax/chapters/" -> SiteAnswer("<div class=\"listing-chapters_wrap\"></div>")
    "/manga/walled/" -> SiteAnswer("""<div class="login-wall"><p>Log in to see this novel.</p></div>""")
    else -> null
}

class MadaraBaseTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val stub = SiteStub(::recordedSite)

    private fun source(overrides: String = QUIET) =
        Madara(themeSettingsOf(themedSite("madara", BASE_URL, overrides)), stub.client, filterCacheIn(folder.root))

    @Test
    fun theDetailsAndTheChaptersComeFromThePageAndTheAjaxOfTheNovel() = runTest {
        val update = source().getNovelUpdate(LANTERN, emptyList(), fetchDetails = true, fetchChapters = true)

        val novel = update.novel()
        val chapters = update.chapters()

        assertEquals("Ada Quill", novel.author)
        assertEquals(NOVEL, novel.url)
        assertEquals("101", novel.postId)
        assertEquals(listOf("Chapter 3", "Chapter 2", "Chapter 1"), chapters.map { it.name })
        assertEquals(listOf(NOVEL, "${NOVEL}ajax/chapters/"), stub.paths)
    }

    @Test
    fun aListAskedByThePostIdNeedsNoPageOfTheNovel() = runTest {
        val source = source("""{"site": {"sendViewCount": false}, "chapters": {"mode": "adminAjax"}}""")

        val chapters = source.getNovelUpdate(KEPT, emptyList(), fetchDetails = false, fetchChapters = true).chapters()

        assertEquals(3, chapters.size)
        assertEquals(listOf("/wp-admin/admin-ajax.php"), stub.paths)
    }

    @Test
    fun theChaptersOfANovelWhosePathChangedAreAskedAtItsNewAddress() = runTest {
        val moved = KEPT.copy(url = "/manga/lantern-keeper/")

        val chapters = source().getNovelUpdate(moved, emptyList(), fetchDetails = false, fetchChapters = true)
            .chapters()

        assertEquals(3, chapters.size)
        assertEquals(
            listOf("/manga/lantern-keeper/", "/?post_type=wp-manga&p=101", "${NOVEL}ajax/chapters/"),
            stub.paths,
        )
    }

    @Test
    fun aSiteThatListsItsChaptersInThePageNeedsNoOtherRequest() = runTest {
        val source = source("""{"site": {"sendViewCount": false}, "chapters": {"mode": "page"}}""")

        val update = source.getNovelUpdate(LANTERN, emptyList(), fetchDetails = false, fetchChapters = true)

        val chapters = update.chapters()

        assertEquals(listOf("Chapter 4", "Chapter 3", "Chapter 2", "Chapter 1"), chapters.map { it.name })
        assertTrue(chapters.first().isLocked)
        assertEquals(listOf(NOVEL), stub.paths)
    }

    @Test
    fun aNovelWhosePathChangedIsFoundAgainByItsPostId() = runTest {
        val moved = KEPT.copy(url = "/manga/lantern-keeper/")

        val novel = source().getNovelUpdate(moved, emptyList(), fetchDetails = true, fetchChapters = false).novel()

        assertEquals("The Lantern Keeper", novel.title)
        assertEquals("/manga/lantern-keeper/", novel.url)
        assertEquals(listOf("/manga/lantern-keeper/", "/?post_type=wp-manga&p=101"), stub.paths)
    }

    @Test
    fun aChallengeInPlaceOfThePageOfANovelIsNoOrdinaryError() = runTest {
        val challenge = SiteAnswer("", 403, mapOf("Server" to "cloudflare", "cf-mitigated" to "challenge"))
        val stub = SiteStub { challenge }
        val source = Madara(themeSettingsOf(themedSite("madara", BASE_URL, QUIET)), stub.client,
            filterCacheIn(folder.root))

        val failure = runCatching {
            source.getNovelUpdate(LANTERN, emptyList(), fetchDetails = true, fetchChapters = false).novel()
        }.exceptionOrNull()

        assertEquals("$BASE_URL$NOVEL", (failure as? CloudflareChallengeException)?.url)
    }

    @Test
    fun theAddressOfAChapterOpensItsNovel() = runTest {
        val page = source().getSearchNovel(1, "$BASE_URL${NOVEL}chapter-1/", FilterList())

        assertEquals(listOf("The Lantern Keeper"), page.novels.map { it.title })
        assertEquals(listOf(NOVEL), page.novels.map { it.url })
        assertEquals(listOf("${NOVEL}chapter-1/", "/?post_type=wp-manga&p=101"), stub.paths)
    }

    @Test
    fun theAddressOfAnotherSiteOpensNothing() = runTest {
        val page = source().getSearchNovel(1, "https://elsewhere.test${NOVEL}", FilterList())

        assertEquals(emptyList<SNovel>(), page.novels)
        assertEquals(emptyList<String>(), stub.paths)
    }

    @Test
    fun theTextOfAChapterIsItsParagraphsWithoutAdsNorDecoys() = runTest {
        val text = source().getChapterText(SChapter(url = "${NOVEL}chapter-1/", name = "Chapter 1"))

        assertEquals(TEXT, text)
    }

    @Test
    fun aChapterListedLockedFailsWithoutARequest() = runTest {
        val chapter = SChapter(url = "${NOVEL}chapter-9/", name = "Chapter 9").markedLocked()

        val error = runCatching { source().getChapterText(chapter) }.exceptionOrNull()

        assertTrue(error is ChapterTextException.Locked)
        assertEquals(emptyList<String>(), stub.paths)
    }

    @Test
    fun aChapterForMembersIsLocked() = runTest {
        val error = runCatching { source().getChapterText(SChapter(url = "${NOVEL}chapter-4/", name = "4")) }
            .exceptionOrNull()

        assertTrue(error is ChapterTextException.Locked)
    }

    @Test
    fun aChallengePageIsNeverAnEmptyChapter() = runTest {
        val error = runCatching { source().getChapterText(SChapter(url = "${NOVEL}chapter-5/", name = "5")) }
            .exceptionOrNull()

        assertTrue(error is ChapterTextException.TooShort)
    }

    @Test
    fun thePageOfANovelCountsItsView() = runTest {
        val counted = CountDownLatch(1)
        val counting = SiteStub { request ->
            if (request.url.encodedPath == "/wp-admin/admin-ajax.php") counted.countDown()

            recordedSite(request) ?: SiteAnswer("1")
        }

        val settings = themeSettingsOf(themedSite("madara", BASE_URL))
        val source = Madara(settings, counting.client, filterCacheIn(folder.root))

        source.getNovelUpdate(LANTERN, emptyList(), fetchDetails = true, fetchChapters = false).novel()

        assertTrue(counted.await(5, TimeUnit.SECONDS))
    }

    // keiyoushi's site class of Madara: it overrides one hook and keeps the rest of its engine.
    @Test
    fun aSiteClassOfTheThemeReadsTheRowsOfItsChapterListItself() = runTest {
        val settings = themeSettingsOf(themedSite("madara", BASE_URL, QUIET))
        val source = UpperCaseMadara(settings, stub.client, filterCacheIn(folder.root))

        val chapters = source.getChapterList(KEPT)

        assertEquals(listOf("CHAPTER 3", "CHAPTER 2", "CHAPTER 1"), chapters.map { it.name })
    }

    @Test
    fun aNovelWhoseSiteListsNoChapterFailsAsMihonRefusesIt() = runTest {
        val empty = KEPT.copy(url = "/manga/empty/", title = "Empty")

        val error = runCatching { source().getChapterList(empty) }.exceptionOrNull()

        assertTrue(error is NoChaptersException)
    }

    // A login wall answered with a 200 must not read as a novel without chapters.
    @Test
    fun theChaptersOfAPageThatIsNoLongerTheNovelFail() = runTest {
        val walled = SNovel(url = "/manga/walled/", title = "Walled")

        val error = runCatching { source().getNovelUpdate(walled, emptyList(), false, fetchChapters = true).chapters() }
            .exceptionOrNull()

        assertTrue(error is PageChangedException)
    }
}

/** A site of Madara whose chapter names the class writes in capitals. */
private class UpperCaseMadara(settings: ThemeSettings, network: OkHttpClient, cache: FilterDataCache) :
    Madara(settings, network, cache) {

    override fun chapterFromElement(element: Element): SChapter? =
        super.chapterFromElement(element)?.let { it.copy(name = it.name.uppercase()) }
}
