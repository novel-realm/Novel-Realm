package com.novelrealm.mobile.app.notify.display

import com.novelrealm.mobile.core.data.inbox.noticeKind
import com.novelrealm.mobile.core.data.inbox.notificationDestination
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import org.junit.Assert.assertEquals
import org.junit.Test

class PushMessageTest {
    @Test
    fun theAlertKeepsTheInboxSequence() {
        val message = pushMessageOf(inboxNotice("bell-30"), 7)

        assertEquals(100L, message.seq)
        assertEquals(7L, message.target.recipientId)
        assertEquals("bell-30", message.target.noticeKey)
    }

    @Test
    fun theActorIsTheOneStillVisibleToTheReader() {
        val row = inboxNotice("bell-30").copy(actorPseudo = null)

        assertEquals(null, pushMessageOf(row, 7).notice.actorPseudo)
    }

    @Test
    fun aTypeThisVersionDoesNotKnowStillReads() {
        assertEquals("FUTURE", pushMessageOf(inboxNotice("social-1", "FUTURE"), 7).notice.kind)
    }

    @Test
    fun groupedLikesKeepTheirCount() {
        val row = inboxNotice("social-1", "POST_LIKE").copy(eventCount = 4)

        val message = pushMessageOf(row, 7)

        assertEquals(4, message.notice.eventCount)
        assertEquals(PushChannel.POST_LIKE, channelOf(message.notice.noticeKind))
    }

    @Test
    fun anAlertCarriesTheChapterItWasAboutAndNoOtherPage() {
        val reply = inboxNotice("bell-30")
        val like = inboxNotice("social-1", "POST_LIKE").copy(postId = 9)

        assertEquals(notificationDestination(reply), pushMessageOf(reply, 7).target.chapter)
        assertEquals(null, pushMessageOf(like, 7).target.chapter)
    }

    @Test
    fun aReactionUpdateReusesTheSameShadeKey() {
        val row = inboxNotice("bell-4", "REACTION")

        assertEquals(pushMessageOf(row, 7).target, pushMessageOf(row.copy(seq = 500), 7).target)
    }
}
