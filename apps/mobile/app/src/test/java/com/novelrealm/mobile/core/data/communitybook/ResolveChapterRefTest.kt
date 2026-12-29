package com.novelrealm.mobile.core.data.communitybook

import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.core.data.catalog.chapterRefResponse
import com.novelrealm.mobile.core.data.catalog.novelRefResponse
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.communitypick.SeededNovel
import com.novelrealm.mobile.core.data.communitypick.linkChapter
import com.novelrealm.mobile.core.data.communitypick.linkNovel
import com.novelrealm.mobile.core.data.communitypick.readNovel
import com.novelrealm.mobile.core.data.passage.quoteAnchor
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResolveChapterRefTest {

    private lateinit var fixture: DatabaseFixture
    private lateinit var tides: SeededNovel

    /** The opener over a phone that reads « Les Marées d'Ardent », the server's work 7, at its address on the site. */
    private suspend fun opener(): CommunityBookOpener {
        fixture = DatabaseFixture.open()
        tides = fixture.readNovel("Les Marées d'Ardent", 5, read = 3)
        fixture.linkNovel(tides.novel.id, serverNovelId = 7)

        val books = CommunityBookRepository(fixture.handler, NovelWriteLocks())
        val novels = ResolveNovelRef(books) { null }

        return CommunityBookOpener(novels, ResolveChapterRef(books, novels))
    }

    private fun chapter(serverChapterId: Long, ordinal: Int, address: String? = null,
        block: Int? = null): CommunityChapter {
        val ref = chapterRefResponse(serverChapterId, ordinal)

        return CommunityChapter(CommunityNovel(7, novelRefResponse(7)), serverChapterId,
            address?.let { ref.copy(address = it) } ?: ref, block = block)
    }

    @Test
    fun aChapterTheLinkLaneKnowsOpensAtThePassageAsked() = runTest {
        val opener = opener()
        fixture.linkChapter(tides.chapter(2).id, 702)

        assertEquals(OpenedBook.Chapter(tides.chapter(2).id, 4, null, null, false), opener.open(chapter(702, 2,
            block = 4)))
    }

    @Test
    fun aQuoteOpensItsChapterWhereItWasWrittenWithTheCardOfAQuoteOfTheMember() = runTest {
        val opener = opener()
        fixture.linkChapter(tides.chapter(2).id, 702)

        val anchor = quoteAnchor(702, blockIndex = 4, textHash = "a1b2")
        val written = StoredAnchor(4, "a1b2").encode()

        assertEquals(OpenedBook.Chapter(tides.chapter(2).id, 4, anchor = written), opener.open(anchor.quotedChapter()))
        assertEquals(OpenedBook.Chapter(tides.chapter(2).id, 4, anchor = written, quoteId = 6),
            opener.open(anchor.quotedChapter(quoteId = 6)))
    }

    @Test
    fun aChapterFoundByItsAddressLearnsItsServerId() = runTest {
        val opener = opener()

        val opened = opener.open(chapter(703, 3, address = "/chapter/3"))
        val link = fixture.handler.await { chapter_linkQueries.getLink(tides.chapter(3).id).awaitAsOneOrNull() }

        assertEquals(OpenedBook.Chapter(tides.chapter(3).id, null, null, null, false), opened)
        assertEquals(703L, link?.server_chapter_id)
    }

    @Test
    fun aChapterTheSiteHasNotListedYetIsMadeProvisionalFromItsLocator() = runTest {
        val opener = opener()

        val opened = opener.open(chapter(709, 9, address = "/chapter/9")) as OpenedBook.Chapter
        val made = ChapterRepository(fixture.handler).getChapterById(opened.chapterId)

        assertEquals(listOf(tides.novel.id, "/chapter/9", "Chapter 9"), listOf(made?.novelId, made?.url, made?.name))
        assertTrue(made?.provisional == true)
        assertTrue(made!!.dateFetch < tides.chapters.minOf { it.dateFetch })
    }

    @Test
    fun aChapterWithoutLocatorOpensItsNovelAndACommentOpensItsDiscussion() = runTest {
        val opener = opener()
        val veiled = CommunityChapter(CommunityNovel(7), 710)
        val comment = chapter(711, 1, address = "/chapter/1").copy(commentId = 8, openComments = true)

        assertEquals(OpenedBook.Novel(tides.novel.id), opener.open(veiled))
        assertEquals(OpenedBook.Chapter(tides.chapter(1).id, null, 8, null, true), opener.open(comment))
        assertNull(opener.open(CommunityNovel(99)))
    }

    @Test
    fun theLocatorsOfAPushReadBackAsTheyWereWritten() {
        val chapter = CommunityChapter(CommunityNovel(7, novelRefResponse(7)), 70, chapterRefResponse(70, 3), block = 4)

        assertEquals(chapter, CommunityRefs.chapter(CommunityRefs.encode(chapter)))
        assertNull(CommunityRefs.chapter("not a locator"))
    }
}
