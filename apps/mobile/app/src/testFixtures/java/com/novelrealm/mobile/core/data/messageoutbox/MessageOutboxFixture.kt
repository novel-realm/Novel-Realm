package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.client.api.DirectMessageApi
import com.novelrealm.client.model.DirectMessageRequest
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.mobile.core.data.card.prints.delivery.PrintSender
import com.novelrealm.mobile.core.data.composer.LocalDraftStore
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.core.data.messagework.MessageWork
import com.novelrealm.mobile.testing.unusedApi
import java.io.File
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher

internal const val AUTHOR = 1L

/** A server that records each message it receives, then answers as [answer] does: without a network until told. */
internal class FakeMessageServer : DirectMessageApi by unusedApi<DirectMessageApi>() {
    val received = mutableListOf<DirectMessageRequest>()
    val texts get() = received.map { it.text }
    var answer: suspend (DirectMessageRequest) -> DirectMessageResponse = { throw IOException("offline") }

    override suspend fun send(id: Long, directMessageRequest: DirectMessageRequest): DirectMessageResponse {
        received += directMessageRequest

        return answer(directMessageRequest)
    }

    /** Takes every message from now on. */
    fun open() {
        answer = { it.stored(received.size.toLong()) }
    }
}

internal fun DirectMessageRequest.stored(id: Long): DirectMessageResponse =
    PendingMessage(clientId.toString(), MessageDraft(text.orEmpty(), kind), Instant.EPOCH.plusSeconds(id).toString())
        .bubble(1, AUTHOR).copy(id = id)

/** The work the outbox asks the phone for, one line per request. */
internal class RecordingMessageWork : MessageWork {
    val asked = mutableListOf<String>()

    override fun renew(account: Long) {
        asked += "renew $account"
    }

    override fun ensure(account: Long) {
        asked += "ensure $account"
    }
}

/** The outbox of the app process: another one on the same [root] is the app started again. */
internal class MessageOutboxFixture(private val scope: CoroutineScope, root: File,
    private val server: DirectMessageApi, var account: Long? = AUTHOR) {
    val drafts = LocalDraftStore(scope, { root }) { account }
    val work = RecordingMessageWork()

    fun store() = MessageOutboxStore(drafts) { account }

    fun outbox(store: MessageOutboxStore = store(), cards: PrintSender = PrintSender.unavailable,
        conversations: ConversationRepository = ConversationRepository(unusedApi())) =
        MessageOutboxRepository(scope, store,
            OutboxServices(MessageRepository(server, unusedApi()), conversations, cards), work)
}

/** In the background of the test, which would otherwise never end while a message still waits. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.outboxFixture(root: File, server: DirectMessageApi) = MessageOutboxFixture(
    CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)), root, server)

internal fun MessageOutboxRepository.write(text: String, chat: Long) =
    send(chat) { it.with(listOf(PendingMessage.from(MessageDraft(text)))) }
