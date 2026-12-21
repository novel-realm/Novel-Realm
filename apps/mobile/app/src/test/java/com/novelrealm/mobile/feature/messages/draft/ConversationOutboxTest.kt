package com.novelrealm.mobile.feature.messages.draft

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.api.DirectMessageApi
import com.novelrealm.client.api.MessageReportApi
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMessageRequest
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import com.novelrealm.mobile.feature.messages.thread.ConversationUpdates
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import com.novelrealm.mobile.core.data.messages.MessageUuidSerializer
import java.util.UUID
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

private val wireJson = Json { serializersModule = SerializersModule { contextual(UUID::class, MessageUuidSerializer) } }

private const val UNAVAILABLE = 503
private const val FIRST_RESEND_MILLIS = 5_001L

class ConversationOutboxTest {
    private val chat = DirectConversationResponse(archived = false, id = 8, lastMessage = null,
        member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux"), muted = false, pinned = false,
        status = ConversationStatus.ACTIVE, unreadCount = 0)
    private val book =
        MessageShareResponse(null, null, null, null, null, 5, null, "Le Nom du vent", null, null, false, false)
    private var state = ConversationUiState(chat = chat)
    private val server = FailingServer()
    private val updates = ConversationUpdates({ state }) { state = it(state) }
    private val outbox = ConversationOutbox(updates, repository(), SavedStateHandle(),
        CoroutineScope(UnconfinedTestDispatcher()))

    @Test
    fun declinedTermsRestoreTheWholeDraftAndStopTheSecondSend() = runTest {
        val draft = MessageDraft("With a book", MessageKind.NOVEL, share = book)
        state = state.copy(draft = draft)
        server.code = 403
        server.reply = """{"code":"COMMUNITY_TERMS_REQUIRED"}"""

        outbox.send()

        assertEquals(1, server.bodies.size)
        assertEquals(draft, state.draft)
        assertTrue(state.pending.isEmpty())
        assertFalse(state.refused)
    }

    @Test
    fun declinedTermsOnReconnectRequireAnExplicitRetryForTheRestOfTheQueue() = runTest {
        state = state.copy(draft = MessageDraft("With a book", MessageKind.NOVEL, share = book))
        outbox.send()
        assertEquals(2, server.bodies.size)

        server.code = 403
        server.reply = """{"code":"COMMUNITY_TERMS_REQUIRED"}"""
        outbox.online()
        outbox.online()

        assertEquals(3, server.bodies.size)
        assertEquals(2, state.pending.size)
        assertTrue(state.pending.all { it.failed && !it.waiting })
    }

    @Test
    fun aCardWithTextGoesAsTwoMessagesTheCardFirst() = runTest {
        state = state.copy(draft = MessageDraft("Lisez-le", MessageKind.NOVEL, share = book))

        outbox.send()

        assertEquals(listOf(MessageKind.NOVEL, MessageKind.TEXT), state.pending.map { it.draft.kind })
        assertEquals(2, server.bodies.size)
        assertTrue(server.bodies.first().contains(""""kind":"NOVEL""""))
        assertTrue(server.bodies.last().contains("Lisez-le"))
        assertEquals(MessageDraft(), state.draft)
    }

    @Test
    fun withoutNetworkMessagesWaitAndGoAgainWhenItReturns() = runTest {
        state = state.copy(draft = MessageDraft("Hello"))

        outbox.send()
        assertTrue(state.pending.single().waiting)

        outbox.online()

        assertEquals(2, server.bodies.size)
        assertEquals(server.bodies.first(), server.bodies.last())
    }

    @Test
    fun anOfflineSendStopsRetryingWhenTheRecipientLeaves() = runTest {
        state = state.copy(draft = MessageDraft("Hello @Margaux", mentions = listOf(chat.member)))
        outbox.send()

        val pending = state.pending.single()

        state = state.copy(chat = chat.copy(member = chat.member.copy(deleted = true)))
        outbox.reconcile()
        outbox.online()
        outbox.retry(pending.clientId)

        assertFalse(state.canWrite)
        assertTrue(state.pending.single().failed)
        assertTrue(state.pending.single().draft.mentions.isEmpty())
        assertEquals("Hello @Margaux", state.pending.single().draft.text)
        assertEquals(1, server.bodies.size)
    }

    @Test
    fun aWaitingMessageIsKeptUnsentWithTheDraftsWhenTheRecipientClosesTheConversation() = runTest {
        state = state.copy(draft = MessageDraft("Hello"))
        outbox.send()

        val pending = state.pending.single()
        val edited = MessageDraft("Corrected", editingId = 4)
        val setAside = MessageDraft("Later")

        state = state.copy(chat = chat.copy(closed = true), draft = edited, stash = setAside)
        outbox.reconcile()
        outbox.online()
        outbox.retry(pending.clientId)

        assertFalse(state.canWrite)
        assertEquals(listOf(pending.copy(failed = true, waiting = false)), state.pending)
        assertEquals(edited, state.draft)
        assertEquals(setAside, state.stash)
        assertEquals(1, server.bodies.size)
    }

    @Test
    fun aServerFailingForNowLeavesTheMessageWaitingAndSendsItAgainOnItsOwn() = runTest {
        val sent = mutableListOf<DirectMessageRequest>()
        var unavailable = true
        val api = object : DirectMessageApi by unusedApi<DirectMessageApi>() {
            override suspend fun send(id: Long, directMessageRequest: DirectMessageRequest): DirectMessageResponse {
                sent += directMessageRequest

                if (unavailable) throw HttpException(retrofit2.Response.error<Unit>(UNAVAILABLE, "".toResponseBody()))

                throw SerializationException("older contract")
            }
        }

        val resending = ConversationOutbox(updates, MessageRepository(api, unusedApi()), SavedStateHandle(),
            backgroundScope)
        state = state.copy(draft = MessageDraft("Hello"))

        resending.send()

        val waiting = state.pending.single()
        unavailable = false
        advanceTimeBy(FIRST_RESEND_MILLIS)
        runCurrent()

        assertTrue(waiting.waiting)
        assertEquals(0, state.notices.size)
        assertEquals(2, sent.size)
        assertEquals(sent.first(), sent.last())
        assertEquals(emptyList<PendingMessage>(), state.pending)
    }

    @Test
    fun aResendAndTheNetworkComingBackAtOnceSendEachWaitingMessageOnce() = runTest {
        val sent = mutableListOf<UUID?>()
        var gate: CompletableDeferred<Unit>? = null
        val api = object : DirectMessageApi by unusedApi<DirectMessageApi>() {
            override suspend fun send(id: Long, directMessageRequest: DirectMessageRequest): DirectMessageResponse {
                sent += directMessageRequest.clientId

                val open = gate ?: throw IOException("offline")
                open.await()

                throw SerializationException("older contract")
            }
        }

        val twice = ConversationOutbox(updates, MessageRepository(api, unusedApi()), SavedStateHandle(),
            CoroutineScope(UnconfinedTestDispatcher()))
        state = state.copy(draft = MessageDraft("Un"))
        twice.send()
        state = state.copy(draft = MessageDraft("Deux"))
        twice.send()

        val waiting = state.pending.map { it.clientId }
        val open = CompletableDeferred<Unit>()
        gate = open
        sent.clear()
        launch { twice.online() }
        launch { twice.online() }
        runCurrent()
        open.complete(Unit)
        runCurrent()

        assertEquals(waiting, sent)
        assertEquals(emptyList<PendingMessage>(), state.pending)
    }

    @Test
    fun aServerRefusalFailsTheMessageAndAForbiddenOneClosesTheField() = runTest {
        server.code = 400
        state = state.copy(draft = MessageDraft("Hello"))

        outbox.send()
        assertTrue(state.pending.single().failed)
        assertEquals(1, state.notices.size)

        server.code = 403
        outbox.retry(state.pending.single().clientId)
        assertTrue(state.refused)
    }

    private fun repository(): MessageRepository {
        val retrofit = Retrofit.Builder().baseUrl("http://localhost/")
            .client(OkHttpClient.Builder().addInterceptor(server).build())
            .addConverterFactory(wireJson.asConverterFactory("application/json".toMediaType()))
            .build()

        return MessageRepository(retrofit.create(DirectMessageApi::class.java),
            retrofit.create(MessageReportApi::class.java))
    }

    /** Records each body, then fails without a network, or with [code] when it is set. */
    private class FailingServer : Interceptor {
        val bodies = mutableListOf<String>()
        var code: Int? = null
        var reply = "{}"

        override fun intercept(chain: Interceptor.Chain): Response {
            bodies += Buffer().also { chain.request().body?.writeTo(it) }.readUtf8()

            val status = code ?: throw IOException("offline")

            return Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(status)
                .message("stub").body(reply.toResponseBody("application/json".toMediaType())).build()
        }
    }
}
