package com.novelrealm.mobile.core.data.inbox

import com.novelrealm.mobile.feature.inbox.feed.inboxNotice

import com.novelrealm.mobile.core.data.catalog.chapterRefResponse
import com.novelrealm.mobile.core.data.catalog.novelRefResponse
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private val chapter = CommunityChapter(CommunityNovel(7), 70)

class ChapterDestinationTest {
    @Test
    fun aNewChapterFromAnOlderServerOpensNothing() {
        assertNull(notificationDestination(inboxNotice("bell-3", "NEW_CHAPTER")))
    }

    @Test
    fun chapterAndPassageCommentsKeepTheirExactMessageAndPlace() {
        val row = inboxNotice("bell-1")
        val passage = row.copy(commentKind = "PASSAGE_COMMENT", blockIndex = 2)

        assertEquals(chapter.copy(commentId = 12, openComments = true), notificationDestination(row))
        assertEquals(chapter.copy(block = 2, commentId = 12), notificationDestination(passage))
    }

    @Test
    fun aNoticeCarriesTheLocatorsThatFindItsBookOnThePhone() {
        val novelRef = novelRefResponse(7, "Dune")
        val chapterRef = chapterRefResponse(70, 5)
        val row = inboxNotice("bell-1").copy(novelRef = novelRef, chapterRef = chapterRef)

        val destination = notificationDestination(row)

        assertEquals(CommunityChapter(CommunityNovel(7, novelRef), 70, chapterRef, commentId = 12, openComments = true),
            destination)
    }

    @Test
    fun aWithheldExcerptStillOpensThePlaceTheUserChoseToSee() {
        val masked = inboxNotice("bell-1", "MENTION").copy(excerpt = null, commentKind = "PASSAGE_COMMENT",
            blockIndex = 4)

        assertEquals(chapter.copy(block = 4, commentId = 12), notificationDestination(masked))
    }

    @Test
    fun aLostPassageAndADeletedChapterNeverOpenAnUnrelatedComment() {
        val row = inboxNotice("bell-1")

        assertNull(notificationDestination(row.copy(commentKind = "PASSAGE_COMMENT", blockIndex = null)))
        assertNull(notificationDestination(row.copy(chapterId = null)))
        assertNull(notificationDestination(row.copy(commentId = null)))
        assertNull(notificationDestination(inboxNotice("social-8", "FUTURE")))
    }
}
