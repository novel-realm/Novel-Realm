package com.novelrealm.mobile.feature.messages.draft

import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.mobile.core.data.messageoutbox.AUTHOR
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.data.messageoutbox.UnsentMessages
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftChangesTest {
    private val chat = DirectConversationResponse(archived = false, id = 8, lastMessage = null,
        member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux"), muted = false, pinned = false,
        status = ConversationStatus.ACTIVE, unreadCount = 0)
    private val book = MessageShareResponse(null, null, null, null, null, 5, null, "Book", null, null, false, false)
    private val message = PendingMessage.from(MessageDraft("Sent")).bubble(chat.id, AUTHOR).copy(id = 4)
    private var state = ConversationUiState(chat = chat)
    private var unsent = UnsentMessages()

    private fun compose(action: ConversationAction) {
        unsent = unsent.composed(action, state)
    }

    @Test
    fun aNoteCanBeClearedAndItsMarkChangedWithoutReplacingTheDraft() {
        val draft = MessageDraft("A draft", MessageKind.NOVEL, share = book, spoiler = true)
        val original = message.copy(kind = MessageKind.NOVEL, share = book, spoiler = true)
        unsent = UnsentMessages(draft)

        compose(ConversationAction.Edit(original))
        compose(ConversationAction.Text(""))
        compose(ConversationAction.ToggleSpoiler)

        assertTrue(unsent.draft.valid)
        assertEquals(false, unsent.draft.editRequest().spoiler)
        assertEquals("", unsent.draft.editRequest().text)

        compose(ConversationAction.CancelContext)
        assertEquals(draft, unsent.draft)
    }

    @Test
    fun aReplyOutsideThePageKeepsItsTargetButCannotQuoteUnverifiedWords() {
        val root = message.copy(senderId = chat.member.id, text = "Private")
        compose(ConversationAction.Reply(root))

        val draft = unsent.draft.copy(text = "My reply")
        val held = UnsentMessages(draft, draft, listOf(PendingMessage.from(draft)))
        val fresh = held.reopened(state.copy(messages = listOf(message.copy(id = 8))))

        assertEquals(root.id, fresh.draft.reply?.id)
        assertEquals("My reply", fresh.draft.text)
        assertNull(fresh.draft.reply?.excerpt)
        assertNull(fresh.stash?.reply?.excerpt)
        assertNull(fresh.pending.single().draft.reply?.excerpt)
        assertEquals(held.pending.single().key, fresh.pending.single().key)
    }

    @Test
    fun aReplyNeverQuotesProtectedWordsEvenAfterRevealOrALaterEdit() {
        val root = message.copy(senderId = chat.member.id, text = "Private")
        compose(ConversationAction.Reply(root))

        assertEquals(root.text, unsent.draft.reply?.excerpt)

        state = state.copy(messages = listOf(root.copy(spoiler = true)))
        unsent = unsent.reopened(state)

        assertEquals(true, unsent.draft.reply?.spoilerHidden)
        assertNull(unsent.draft.reply?.excerpt)
        assertFalse(unsent.draft.spoiler)

        state = state.copy(revealed = setOf(root.id))
        compose(ConversationAction.Reply(root))

        assertEquals(true, unsent.draft.reply?.spoilerHidden)
        assertNull(unsent.draft.reply?.excerpt)
    }
}
