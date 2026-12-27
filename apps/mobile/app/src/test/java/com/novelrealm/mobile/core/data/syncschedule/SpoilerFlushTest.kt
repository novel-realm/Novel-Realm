package com.novelrealm.mobile.core.data.syncschedule

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpoilerFlushTest {

    @Test
    fun theStatsWaitForTheReadingsNotSentYetAndTheProfileItselfDoesNot() {
        assertTrue(isSpoilerGated("GET", "/api/members/42/stats"))
        assertFalse(isSpoilerGated("GET", "/api/members/42"))
    }

    @Test
    fun theDiscussionsOfTheReaderWaitForNothing() {
        listOf("comments", "passages/reactions", "passages/comments", "quotes", "activity").forEach { discussion ->
            assertFalse(discussion, isSpoilerGated("GET", "/api/chapters/12/$discussion"))
            assertFalse(discussion, isSpoilerGated("POST", "/api/chapters/12/$discussion"))
        }

        assertFalse(isSpoilerGated("GET", "/api/novels/3/comment-counts"))
        assertFalse(isSpoilerGated("GET", "/api/novels/3/reviews"))
    }

    @Test
    fun aPassageOpenedFromElsewhereAndTheCardsOfAConversationWaitForTheReadings() {
        assertTrue(isSpoilerGated("GET", "/api/passages/annotations/9/anchor"))
        assertTrue(isSpoilerGated("GET", "/api/messaging/conversations/4/messages"))
        assertTrue(isSpoilerGated("GET", "/api/messaging/conversations/4/messages/8"))
        assertTrue(isSpoilerGated("GET", "/api/messaging/conversations/4/messages/8/anchor"))
    }

    @Test
    fun theLinesOfTheBellWaitForTheReadingsAndItsCountOrAReceiptDoesNot() {
        assertTrue(isSpoilerGated("GET", "/api/social/notifications"))
        assertTrue(isSpoilerGated("GET", "/api/social/notifications/alerts"))
        assertTrue(isSpoilerGated("GET", "/api/social/notifications/bell-4"))
        assertFalse(isSpoilerGated("GET", "/api/social/notifications/unread-count"))
        assertFalse(isSpoilerGated("PUT", "/api/social/notifications/unread"))
        assertFalse(isSpoilerGated("PUT", "/api/social/notifications/bell-4/read"))
    }

    @Test
    fun aMessageLeavesAndIsReactedToWithoutWaiting() {
        assertFalse(isSpoilerGated("POST", "/api/messaging/conversations/4/messages"))
        assertFalse(isSpoilerGated("PUT", "/api/messaging/conversations/4/messages/8/reaction"))
        assertFalse(isSpoilerGated("GET", "/api/messaging/stream"))
        assertFalse(isSpoilerGated("GET", "/api/messaging/unread"))
    }
}
