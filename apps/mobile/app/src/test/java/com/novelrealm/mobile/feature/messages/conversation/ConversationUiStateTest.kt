package com.novelrealm.mobile.feature.messages.conversation

import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.mobile.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationUiStateTest {
    private val chat = DirectConversationResponse(archived = false, id = 1, lastMessage = null,
        member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Reader"), muted = false, pinned = false,
        status = ConversationStatus.ACTIVE, unreadCount = 0)

    @Test
    fun anOpenConversationHasNoNoticeInPlaceOfItsField() {
        val open = ConversationUiState(chat = chat)

        assertTrue(open.canWrite)
        assertTrue(open.canUnsend)
        assertNull(open.readOnlyNotice)
    }

    @Test
    fun aConversationClosedByTheOtherMemberCanNeitherBeWrittenInNorErased() {
        val closed = ConversationUiState(chat = chat.copy(closed = true))

        assertTrue(closed.readOnly)
        assertFalse(closed.canWrite)
        assertFalse(closed.canUnsend)
        assertEquals(R.string.messages_conversation_closed, closed.readOnlyNotice)
    }

    @Test
    fun aDeletedAccountKeepsItsOwnNoticeAndTheRemovalForEveryone() {
        val former = ConversationUiState(chat = chat.copy(closed = true, member = chat.member.copy(deleted = true)))

        assertFalse(former.canWrite)
        assertTrue(former.canUnsend)
        assertEquals(R.string.messages_conversation_read_only, former.readOnlyNotice)
    }
}
