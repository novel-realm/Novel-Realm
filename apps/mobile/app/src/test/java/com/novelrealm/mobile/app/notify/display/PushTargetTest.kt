package com.novelrealm.mobile.app.notify.display

import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import com.novelrealm.mobile.app.navigation.inbox.destinationOf
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute
import com.novelrealm.mobile.feature.messages.conversation.ConversationRoute
import org.junit.Assert.assertEquals
import org.junit.Test

class PushTargetTest {
    @Test
    fun aChapterCommentKeepsItsServerKeyUntilOpening() {
        assertEquals("bell-30", pushMessageOf(inboxNotice("bell-30"), 7).target.noticeKey)
    }

    @Test
    fun aPassageIsResolvedOnlyOnTap() {
        val row = inboxNotice("bell-30").copy(commentKind = "PASSAGE_COMMENT", blockIndex = 6)

        assertEquals(noticeTarget(row.id, 7), pushMessageOf(row, 7).target)
    }

    @Test
    fun socialIdsCannotCollideWithCommentIds() {
        assertEquals(2, setOf(noticeTarget("bell-1", 7), noticeTarget("social-1", 7)).size)
    }

    @Test
    fun feedAndMessageAlertsOpenTheirOwnRouteEvenWithOverlappingIds() {
        val like = inboxNotice("social-30", "POST_LIKE").copy(postId = 9)
        val dm = inboxNotice("social-31", "DM_REACTION").copy(conversationId = 9)

        assertEquals(PostRoute(9), destinationOf(noticeTarget(like.id, 7).copy(notice = like)))
        assertEquals(ConversationRoute(9), destinationOf(noticeTarget(dm.id, 7).copy(notice = dm)))
    }

    @Test
    fun theRecipientIsPartOfTheTarget() {
        assertEquals(7L, noticeTarget("social-1", 7).recipientId)
    }

    @Test
    fun theGroupKeepsEveryReceipt() {
        val keys = setOf("social-1", "social-2")

        assertEquals(keys, noticeTarget("social-2", 7, keys).grouped)
    }

    @Test
    fun localBookIdsCannotLeakIntoServerTargets() {
        assertEquals(null, noticeTarget("bell-1", 7).novelId)
    }
}
