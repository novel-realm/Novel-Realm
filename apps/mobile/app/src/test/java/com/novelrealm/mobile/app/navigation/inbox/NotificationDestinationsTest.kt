package com.novelrealm.mobile.app.navigation.inbox

import com.novelrealm.mobile.app.notify.display.PushTarget
import com.novelrealm.mobile.core.data.catalog.chapterRefResponse
import com.novelrealm.mobile.core.data.catalog.novelRefResponse
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import com.novelrealm.mobile.feature.messages.conversation.ConversationRoute
import com.novelrealm.mobile.feature.novel.overview.NovelRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute
import org.junit.Assert.assertEquals
import org.junit.Test

private val novel = CommunityNovel(7)

class NotificationDestinationsTest {
    @Test
    fun aPushOfACommentLeadsToItsPassageOrToTheDiscussionUnderTheChapter() {
        val row = inboxNotice("bell-1")
        val passage = row.copy(commentKind = "PASSAGE_COMMENT", blockIndex = 4)

        assertEquals(CommunityChapter(novel, 70, block = 4, commentId = 12),
            destinationOf(PushTarget(1, notice = passage)))
        assertEquals(CommunityChapter(novel, 70, commentId = 12, openComments = true),
            destinationOf(PushTarget(1, notice = row)))
    }

    @Test
    fun aPushCarriesTheCurrentLocators() {
        val novelRef = novelRefResponse(7)
        val chapterRef = chapterRefResponse(70, 3)
        val row = inboxNotice("bell-1").copy(novelRef = novelRef, chapterRef = chapterRef)

        assertEquals(CommunityChapter(CommunityNovel(7, novelRef), 70, chapterRef, commentId = 12, openComments = true),
            destinationOf(PushTarget(1, notice = row)))
    }

    @Test
    fun aPushWithoutItsChapterNeverFallsBackToAnotherDestination() {
        assertEquals(null, destinationOf(PushTarget(30, notice = inboxNotice("bell-30").copy(chapterId = null))))
        assertEquals(null, destinationOf(PushTarget(30)))
    }

    @Test
    fun aPushOfThePhoneItselfOrOfAConversationOpensItsRouteAtOnce() {
        assertEquals(ReaderRoute(10), destinationOf(PushTarget(0, novelId = 1, chapterId = 10, local = true)))
        assertEquals(NovelRoute(1, fromSource = false), destinationOf(PushTarget(0, novelId = 1, local = true)))
        assertEquals(ConversationRoute(conversationId = 5), destinationOf(PushTarget(30, conversationId = 5)))
    }
}
