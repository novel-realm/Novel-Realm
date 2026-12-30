package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.messages.MessagePagingFixture
import com.novelrealm.mobile.core.data.messagework.deliverAll
import com.novelrealm.mobile.core.network.ApiResult
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MessageOutboxRepositoryOpeningTest {
    @get:Rule val folder = TemporaryFolder()

    private val server = FakeMessageServer()
    private val paging = MessagePagingFixture()
    private val peer = DirectMemberResponse(avatarUrl = null, id = 8, pseudo = "Reader")
    private val chat = DirectConversationResponse(archived = false, id = 9, lastMessage = null, member = peer,
        muted = false, pinned = false, status = ConversationStatus.DRAFT, unreadCount = 0)
    private val first = PendingMessage.from(MessageDraft("First"))

    @Test
    fun anExpiredSessionWhileOpeningLeavesTheMessageOnlyForItsAuthor() = runTest {
        val app = outboxFixture(folder.root, server)
        val outbox = app.outbox(conversations = paging.conversations)
        paging.open = { throw refusal(HTTP_UNAUTHORIZED, "") }

        assertNull(outbox.firstMessages.send(peer.id, first, AUTHOR))
        assertTrue(app.store().load(AUTHOR).values.single().pending.single().waiting)

        app.account = null
        outbox.onSessionEnded()
        app.account = 3
        paging.open = { chat }
        server.open()
        outbox.online()
        assertTrue(outbox.unsent.value.isEmpty())
        assertTrue(server.received.isEmpty())

        app.account = AUTHOR
        outbox.online()

        assertEquals(first.clientId, server.received.single().clientId)
    }

    @Test
    fun twoMessagesShareAnOpeningWithoutTakingOverTheDraftOfTheConversation() = runTest {
        val app = outboxFixture(folder.root, server)
        val outbox = app.outbox(conversations = paging.conversations)
        val gate = CompletableDeferred<DirectConversationResponse>()
        val asked = mutableListOf<Long>()
        paging.open = { asked += it; gate.await() }
        server.open()
        outbox.change(chat.id) { it.copy(draft = MessageDraft("Draft")) }

        val entries = listOf(first, PendingMessage.from(MessageDraft("Second")))
        val answers = entries.map { entry ->
            async(start = CoroutineStart.UNDISPATCHED) { outbox.firstMessages.send(peer.id, entry, AUTHOR) }
        }

        outbox.online()
        gate.complete(chat)

        assertEquals(listOf(peer.id), asked)
        assertEquals(entries.map { it.clientId }, server.received.map { it.clientId })
        assertEquals(List(2) { ApiResult.Success(chat.id) }, answers.map { it.await() })
        assertEquals(MessageDraft("Draft"), app.store().load(AUTHOR).values.single().draft)
    }

    @Test
    fun aRestoredMessageWaitsThroughAnOfflineOpeningAndAnOfflinePostUnderOneKey() = runTest {
        val app = outboxFixture(folder.root, server)
        val outbox = app.outbox(conversations = paging.conversations)
        paging.open = { throw refusal(HTTP_UNAUTHORIZED, "") }
        outbox.firstMessages.send(peer.id, first, AUTHOR)
        outbox.onSessionEnded()

        val worker = app.outbox(conversations = MessagePagingFixture().conversations)
        assertFalse(worker.deliverAll(AUTHOR))
        worker.onSessionEnded()

        val restarted = app.outbox(conversations = paging.conversations)
        paging.open = { chat }
        assertFalse(restarted.deliverAll(AUTHOR))
        assertEquals(first.key, app.store().load(AUTHOR).getValue(chat.id).pending.single().key)

        server.open()
        assertTrue(restarted.deliverAll(AUTHOR))
        assertEquals(listOf(first.clientId, first.clientId), server.received.map { it.clientId })
        assertTrue(app.store().load(AUTHOR).isEmpty())
    }
}
