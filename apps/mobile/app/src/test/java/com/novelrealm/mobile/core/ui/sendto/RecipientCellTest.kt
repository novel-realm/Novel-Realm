package com.novelrealm.mobile.core.ui.sendto

import com.novelrealm.client.model.MessagingReach
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipientCellTest {
    private val person = Recipient(2, "Margaux", null, conversationId = 8)

    @Test
    fun anUnavailableRecipientStaysDisabledWithTheReason() {
        val waiting = person.copy(reach = MessagingReach.PENDING)
        val closed = person.copy(reach = MessagingReach.CLOSED)

        assertFalse(waiting.canToggle(NrAvatarMark.None))
        assertFalse(closed.canToggle(NrAvatarMark.None))
        assertEquals(R.string.messages_compose_request_pending_state, waiting.stateLabel(NrAvatarMark.None))
        assertEquals(R.string.messages_compose_cannot_receive_state, closed.stateLabel(NrAvatarMark.None))
        assertEquals(R.string.messages_compose_request_pending_state, waiting.stateLabel(NrAvatarMark.Action))
        assertEquals(R.string.messages_compose_cannot_receive_state, closed.stateLabel(NrAvatarMark.Action))
    }

    @Test
    fun aFailedDeliveryCanBeChangedWhileASentOrQueuedOneCannot() {
        assertTrue(person.canToggle(NrAvatarMark.Failed))
        assertEquals(R.string.messages_send_failed_state, person.stateLabel(NrAvatarMark.Failed))
        assertFalse(person.canToggle(NrAvatarMark.Sent))
        assertFalse(person.canToggle(NrAvatarMark.Waiting))
    }

    @Test
    fun aMemberFoundTwiceKeepsTheConversationAndGainsTheReach() {
        val followed = person.copy(conversationId = null, reach = MessagingReach.CLOSED)
        val other = Recipient(3, "Kenji", null)

        val rows = merged(listOf(person), listOf(other, followed))

        assertEquals(listOf(person.copy(reach = MessagingReach.CLOSED), other), rows)
    }
}
