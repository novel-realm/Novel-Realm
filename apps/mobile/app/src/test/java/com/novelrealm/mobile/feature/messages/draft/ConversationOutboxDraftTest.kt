package com.novelrealm.mobile.feature.messages.draft

import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.messageoutbox.AUTHOR
import com.novelrealm.mobile.core.data.messageoutbox.MESSAGE_LIMIT
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.data.messageoutbox.of
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MENTIONS = 5L
private const val WRITTEN_LONG_AGO = 86_400L

internal class ConversationOutboxDraftTest : ConversationOutboxTestBase() {
    @Test
    fun decliningTermsOnReconnectKeepsNewlyProtectedWordsOutOfTheSavedReply() = runTest {
        val root = message(Instant.EPOCH).copy(senderId = chat.member.id)
        queueReply(root, "My reply")
        assertEquals(root.text, state.pending.single().draft.reply?.excerpt)

        state = state.copy(messages = listOf(root.copy(spoiler = true)))
        outbox.reconcile()

        val veiled = state.pending.single().draft.reply
        assertEquals(true, veiled?.spoilerHidden)
        assertNull(veiled?.excerpt)

        declineTerms()
        messages.online()

        val saved = messages.unsent.value.of(chat.id)
        assertTrue(saved.pending.isEmpty())
        assertEquals("My reply", saved.draft.text)
        assertEquals(veiled, saved.draft.reply)
    }

    @Test
    fun aWaitingMessageAndTheTextBeingTypedAreThereWhenTheConversationOpensAgain() = runTest {
        write(MessageDraft("Hors ligne"))
        outbox.send()
        outbox.compose(ConversationAction.Text("Un brouillon"))

        state = ConversationUiState(chat = chat)
        opened()

        assertEquals("Hors ligne" to true, state.pending.single().let { it.draft.text to it.waiting })
        assertEquals("Un brouillon", state.draft.text)
    }

    @Test
    fun aRefusedMessageGoesBackToAnEmptyFieldOnly() = runTest {
        server.answer = { throw refusal(HTTP_BAD_REQUEST, "") }
        write(MessageDraft("Refused", reply = null))
        outbox.send()

        val refused = state.pending.single()

        outbox.compose(ConversationAction.Text("Being written"))
        outbox.rework(refused.clientId)
        assertEquals("Being written" to 1, state.draft.text to state.pending.size)

        outbox.compose(ConversationAction.Text(""))
        outbox.rework(refused.clientId)
        assertEquals(refused.draft, state.draft)
        assertTrue(state.pending.isEmpty())
        assertTrue(state.focusField)
    }

    @Test
    fun aWaitingMessageGoesBackToTheFieldAndLeavesOnlyOnceCorrected() = runTest {
        write(MessageDraft("Je lis Roman Alpha"))
        outbox.send()
        outbox.rework(state.pending.single().clientId)

        server.received.clear()
        server.open()
        messages.online()
        assertEquals("Je lis Roman Alpha" to 0, state.draft.text to server.received.size)

        outbox.compose(ConversationAction.Text("Je lis Roman Beta"))
        outbox.send()
        assertEquals(listOf("Je lis Roman Beta"), server.texts)
    }

    @Test
    fun aSavedReplyUsesTheCachedVeilEvenBeforeTheFirstNetworkAnswer() = runTest {
        val root = message(Instant.EPOCH).copy(senderId = chat.member.id)
        state = state.copy(messages = listOf(root))
        outbox.compose(ConversationAction.Reply(root))
        assertEquals(root.text, state.draft.reply?.excerpt)

        val hidden = state.draft.reply!!.copy(excerpt = null, spoilerHidden = true)
        val next = message(Instant.now()).copy(id = 9, reply = hidden)
        state = ConversationUiState(chat = chat, messages = listOf(next))
        opened()

        assertEquals(hidden, state.draft.reply)
        outbox.reconcile()
        assertEquals(hidden, messages.unsent.value.of(chat.id).draft.reply)
    }

    @Test
    fun anEditSurvivesPagingUntilWithdrawalAndTypingResumesInTheRestoredDraft() = runTest {
        val recent = message(Instant.now())
        state = state.copy(messages = listOf(recent))
        outbox.compose(ConversationAction.Text("A draft"))
        outbox.compose(ConversationAction.Edit(recent))
        assertTrue(state.focusField)

        opened()
        assertEquals(recent.id, state.draft.editingId)

        state = state.copy(messages = emptyList())
        opened()
        outbox.reconcile()
        assertEquals(recent.id, state.draft.editingId)

        state = state.copy(messages = listOf(message(Instant.now().minusSeconds(WRITTEN_LONG_AGO))))
        outbox.reconcile()
        assertEquals(recent.id, state.draft.editingId)

        state = ConversationUiState(chat = chat, messages = listOf(recent.copy(removed = true, text = null)))

        val reopened = opened()
        assertEquals(MessageDraft("A draft"), state.draft)
        assertNull(messages.unsent.value.of(chat.id).stash)

        reopened.compose(ConversationAction.Text("A draft and more"))
        reopened.reconcile()
        assertEquals("A draft and more", state.draft.text)
    }

    @Test
    fun aTextPastTheLimitIsKeptWholeUntilItIsShortened() = runTest {
        val long = "a".repeat(MESSAGE_LIMIT + 1)

        outbox.compose(ConversationAction.Text(long))
        outbox.send()

        assertEquals(long, state.draft.text)
        assertTrue(state.pending.isEmpty())
    }

    @Test
    fun clearingADraftForgetsItsMentionsWhenTheSameHandleIsTypedAsPlainTextLater() = runTest {
        mention(3)
        assertEquals(listOf(3L), state.draft.mentionedIds)
        outbox.compose(ConversationAction.Text(""))

        val reopened = opened()
        server.open()
        reopened.compose(ConversationAction.Text("Look up @Reader3"))
        reopened.send()

        val sent = server.received.single()
        assertEquals("Look up @Reader3", sent.text)
        assertNull(sent.mentionedUserIds)
    }

    @Test
    fun aSixthMemberIsNotMentionedAndTheReaderHearsItUntilANameLeavesTheText() = runTest {
        (1L..MENTIONS).forEach { mention(it) }
        assertTrue(state.notices.isEmpty())

        mention(MENTIONS + 1)
        assertEquals((1L..MENTIONS).toList(), state.draft.mentions.map { it.id })
        assertEquals(UiText.Plural(R.plurals.error_api_too_many_message_mentions, MENTIONS.toInt()),
            state.notices.single().message)

        outbox.compose(ConversationAction.Text(state.draft.text.replace("@Reader1 ", "")))
        mention(MENTIONS + 1)
        assertEquals((2L..MENTIONS + 1).toList(), state.draft.mentions.map { it.id })
    }

    /** Leaves [text], written in answer to [root], waiting for a network. */
    private suspend fun queueReply(root: DirectMessageResponse, text: String) {
        state = state.copy(messages = listOf(root))
        outbox.compose(ConversationAction.Reply(root))
        outbox.compose(ConversationAction.Text(text))
        outbox.send()
    }

    private fun mention(id: Long) {
        val member = DirectMemberResponse(avatarUrl = null, id = id, pseudo = "Reader$id")

        outbox.compose(ConversationAction.Mention(member, state.draft.text + "@${member.pseudo} "))
    }

    private fun message(at: Instant): DirectMessageResponse =
        PendingMessage.from(MessageDraft("Sent"), at).bubble(chat.id, AUTHOR).copy(id = 4)
}
