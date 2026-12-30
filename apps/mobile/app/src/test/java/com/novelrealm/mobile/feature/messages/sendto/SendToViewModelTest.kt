package com.novelrealm.mobile.feature.messages.sendto

import com.novelrealm.client.api.DirectConversationApi
import com.novelrealm.client.api.DirectMessageApi
import com.novelrealm.client.api.MemberFollowApi
import com.novelrealm.client.api.MemberProfileApi
import com.novelrealm.client.api.MemberSafetyApi
import com.novelrealm.client.api.MemberSuggestionApi
import com.novelrealm.client.api.MessagingCandidateApi
import com.novelrealm.client.api.ProfileApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessagePostResponse
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.MessagingReach
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxFixture
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.messages.MessageDirectoryRepository
import com.novelrealm.mobile.core.data.messages.MessagePagingFixture
import com.novelrealm.mobile.core.data.messages.MessageUuidSerializer
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.data.messages.ConversationServices
import com.novelrealm.mobile.core.ui.sendto.Recipient
import com.novelrealm.mobile.core.data.sendto.SendItem
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import java.util.UUID
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

private val wireJson = Json {
    ignoreUnknownKeys = true
    serializersModule = SerializersModule { contextual(UUID::class, MessageUuidSerializer) }
}

class SendToViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    @get:Rule val folder = TemporaryFolder()

    private val book =
        MessageShareResponse(null, null, null, null, null, 5, null, "Le Nom du vent", null, null, false, false)
    private val margaux = Recipient(2, "Margaux", null, conversationId = 8, reach = MessagingReach.OPEN)
    private val kenji = Recipient(3, "Kenji", null, reach = MessagingReach.OPEN)
    private val server = MessagingServer()
    private val viewModel by lazy { viewModel() }

    @Test
    fun aRecipientPageRetryKeepsPicksAndStopsAtTheFinalCursor() = runTest {
        val pages = MessagePagingFixture()
        val model = SendToViewModel(ConversationServices(pages.directory, pages.conversations, outbox(unusedApi())))
        model.onAction(SendToAction.Open(SendItem.Share(book)))
        model.onAction(SendToAction.Toggle(model.uiState.value.people.single()))
        model.onAction(SendToAction.More)

        val failed = model.uiState.value
        assertTrue(failed.nextPage.canStart(retry = true))
        assertEquals(listOf(margaux.id), failed.people.map { it.id })

        pages.beforeAppend = {}
        model.onAction(SendToAction.More)
        assertEquals(listOf(null, "second"), pages.cursors)

        model.onAction(SendToAction.RetryMore)
        model.onAction(SendToAction.More)

        val restored = model.uiState.value
        assertEquals(listOf(null, "second", "second"), pages.cursors)
        assertEquals(setOf(margaux.id), restored.pickedIds)
        assertEquals(listOf(margaux.id, kenji.id), restored.people.map { it.id })
        assertNull(restored.nextPage.cursor)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun thePeopleFoundStayWhileTheMemberTypesAndNeverStandForThoseFollowed() = runTest {
        val pages = MessagePagingFixture()
        val model = SendToViewModel(ConversationServices(pages.directory, pages.conversations, outbox(unusedApi())))
        model.onAction(SendToAction.Open(SendItem.Share(book)))
        model.onAction(SendToAction.Search("K"))
        advanceUntilIdle()

        model.onAction(SendToAction.Search("Ke"))
        assertEquals(listOf(kenji.id), model.uiState.value.people.map { it.id })

        model.onAction(SendToAction.Close)

        assertEquals(emptyList<Recipient>(), model.uiState.value.people)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun aConversationClosedByTheOtherMemberIsNeitherARecentNorAResult() = runTest {
        val pages = MessagePagingFixture()
        pages.chats = listOf(DirectConversationResponse(archived = false, closed = true, id = 9, lastMessage = null,
            member = DirectMemberResponse(avatarUrl = null, id = 4, pseudo = "Zoé"), muted = false, pinned = false,
            status = ConversationStatus.ACTIVE, unreadCount = 0))
        val model = SendToViewModel(ConversationServices(pages.directory, pages.conversations, outbox(unusedApi())))

        model.onAction(SendToAction.Open(SendItem.Share(book)))

        assertEquals(emptyList<Recipient>(), model.uiState.value.recents)
        assertEquals(listOf(margaux.id), model.uiState.value.people.map { it.id })

        model.onAction(SendToAction.Search("Zoé"))
        advanceUntilIdle()

        assertFalse(model.uiState.value.loading)
        assertEquals(emptyList<Recipient>(), model.uiState.value.people)
    }

    @Test
    fun theItemGoesToOnePersonInTheirConversationAndTheSheetGivesWayToTheReceipt() = runTest {
        viewModel.onAction(SendToAction.Open(SendItem.Share(book)))
        viewModel.onAction(SendToAction.Toggle(kenji))
        viewModel.onAction(SendToAction.Send)
        settled()

        val state = viewModel.uiState.value
        assertEquals(listOf("open 3", "send 103 NOVEL"), server.writes)
        assertEquals(UiText.Resource(R.string.messages_send_receipt_one), state.receipts.single().message)
        assertEquals(103L, state.receipts.single().conversationId)
    }

    @Test
    fun theNoteTravelsWithTheItemForEachPersonAndTheReceiptCountsThem() = runTest {
        viewModel.onAction(SendToAction.Open(SendItem.Share(book)))
        viewModel.onAction(SendToAction.Toggle(margaux))
        viewModel.onAction(SendToAction.Toggle(kenji))
        viewModel.onAction(SendToAction.Note("Lisez-le"))
        viewModel.onAction(SendToAction.Send)
        settled()

        val state = viewModel.uiState.value
        assertEquals(setOf("send 8 NOVEL", "open 3", "send 103 NOVEL"),
            server.writes.toSet())
        assertEquals(UiText.Plural(R.plurals.messages_send_receipt_many, 2), state.receipts.single().message)
        assertNull(state.receipts.single().conversationId)
    }

    @Test
    fun aRefusalKeepsTheSheetOpenAndARetrySendsOnlyWhatDidNotGo() = runTest {
        server.failing += 103L
        viewModel.onAction(SendToAction.Open(SendItem.Share(book)))
        viewModel.onAction(SendToAction.Toggle(margaux))
        viewModel.onAction(SendToAction.Toggle(kenji))
        viewModel.onAction(SendToAction.Send)
        settled()

        val failed = viewModel.uiState.value
        assertEquals(emptyList<SendReceipt>(), failed.receipts)
        assertFalse(failed.done)
        assertEquals(listOf(kenji.id), failed.failed.map { it.id })
        assertTrue(failed.sent(margaux))
        assertEquals(UiText.Resource(R.string.messages_send_retry), failed.buttonLabel())

        server.failing.clear()
        server.writes.clear()
        viewModel.onAction(SendToAction.Send)
        settled()

        assertEquals(listOf("send 103 NOVEL"), server.writes)
        assertEquals(UiText.Plural(R.plurals.messages_send_receipt_many, 2),
            viewModel.uiState.value.receipts.single().message)
    }

    @Test
    fun aPostGoesAsAPostMessageThatNamesIt() = runTest {
        val post = MessagePostResponse(postId = 42, available = true, author = null, excerpt = "Relu deux fois",
            thumbnailUrl = null, bookTitle = "Le Nom du vent", spoilerHidden = false, spoiler = false)
        viewModel.onAction(SendToAction.Open(SendItem.Post(post)))
        viewModel.onAction(SendToAction.Toggle(kenji))
        viewModel.onAction(SendToAction.Send)
        settled()

        assertEquals(listOf("open 3", "send 103 POST 42"), server.writes)
        assertEquals(UiText.Resource(R.string.messages_send_receipt_one),
            viewModel.uiState.value.receipts.single().message)
    }

    @Test
    fun aPersonWhoseRequestWaitsForAnAnswerIsNotOfferedAndIsLetGoOnceTheListsKnow() = runTest {
        val pages = MessagePagingFixture()
        val model = SendToViewModel(ConversationServices(pages.directory, pages.conversations, outbox(unusedApi())))
        val waiting = kenji.copy(reach = MessagingReach.PENDING)

        model.onAction(SendToAction.Open(SendItem.Share(book)))
        model.onAction(SendToAction.Toggle(waiting))

        assertFalse(waiting.enabled)
        assertEquals(emptySet<Long>(), model.uiState.value.pickedIds)

        val picked = SendToUiState(people = listOf(waiting), picked = listOf(margaux, kenji))
        assertEquals(listOf(margaux), picked.withFreshPicks().picked)
    }

    @Test
    fun aRequestStillWaitingIsNotOfferedEvenWhenTheServerCannotSaySo() = runTest {
        val pages = MessagePagingFixture()
        pages.chats = listOf(DirectConversationResponse(archived = false, id = 9, lastMessage = null,
            member = DirectMemberResponse(avatarUrl = null, id = 4, pseudo = "Zoé"), muted = false, pinned = false,
            status = ConversationStatus.OUTGOING_REQUEST, unreadCount = 0))
        val model = SendToViewModel(ConversationServices(pages.directory, pages.conversations, outbox(unusedApi())))

        model.onAction(SendToAction.Open(SendItem.Share(book)))

        val waiting = model.uiState.value.recents.single()
        model.onAction(SendToAction.Toggle(waiting))

        assertTrue(waiting.pending)
        assertEquals(emptySet<Long>(), model.uiState.value.pickedIds)
    }

    @Test
    fun ourOwnRequestNowPendingKeepsThePersonItReachedAmongThePicks() {
        val stranger = kenji.copy(reach = MessagingReach.REQUEST)
        val sent = SendToUiState(people = listOf(kenji.copy(reach = MessagingReach.PENDING)), picked = listOf(stranger),
            deliveries = mapOf(kenji.id to Delivery(conversationId = 103)))

        assertEquals(listOf(stranger), sent.withFreshPicks().picked)
        assertEquals(listOf(stranger), sent.rows())
    }

    @Test
    fun anAnswerThatDoesNotReadIsStillAMessageThatLeft() = runTest {
        server.unreadable += 103L
        viewModel.onAction(SendToAction.Open(SendItem.Share(book)))
        viewModel.onAction(SendToAction.Toggle(kenji))
        viewModel.onAction(SendToAction.Send)
        settled()

        assertEquals(listOf("open 3", "send 103 NOVEL"), server.writes)
        assertEquals(emptyList<Recipient>(), viewModel.uiState.value.failed)
        assertEquals(UiText.Resource(R.string.messages_send_receipt_one),
            viewModel.uiState.value.receipts.single().message)
    }

    @Test
    fun aRequestWithANoteStillShowsTheRequestNotice() = runTest {
        val stranger = kenji.copy(reach = MessagingReach.REQUEST)
        viewModel.onAction(SendToAction.Open(SendItem.Share(book)))
        viewModel.onAction(SendToAction.Toggle(stranger))
        viewModel.onAction(SendToAction.Note("Lisez-le"))

        assertEquals(UiText.Resource(R.string.messages_send_request_one), viewModel.uiState.value.reachLine())

        viewModel.onAction(SendToAction.Send)
        settled()

        assertEquals(listOf("open 3", "send 103 NOVEL"), server.writes)
    }

    /** Retrofit hands a refused call back on another thread: the test waits for the last delivery in real time. */
    private suspend fun settled(realTime: CoroutineDispatcher = Dispatchers.Default) = withContext(realTime) {
        withTimeout(TIMEOUT) { viewModel.uiState.first { !it.sending } }
    }

    private fun viewModel(): SendToViewModel {
        val inline = object : AbstractExecutorService() {
            override fun execute(command: Runnable) = command.run()

            override fun shutdown() = Unit

            override fun shutdownNow(): List<Runnable> = emptyList()

            override fun isShutdown() = false

            override fun isTerminated() = false

            override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
        }

        val retrofit = Retrofit.Builder().baseUrl("http://localhost/")
            .client(OkHttpClient.Builder().dispatcher(Dispatcher(inline)).addInterceptor(server).build())
            .addConverterFactory(wireJson.asConverterFactory("application/json".toMediaType()))
            .build()
        val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
        val follows = retrofit.create(MemberFollowApi::class.java)
        val relationships = RelationshipRepository(follows, retrofit.create(MemberSafetyApi::class.java),
            retrofit.create(MemberSuggestionApi::class.java))
        val directory = MessageDirectoryRepository(retrofit.create(MessagingCandidateApi::class.java),
            follows, relationships, retrofit.create(ProfileApi::class.java), session, MemberRepository(
                retrofit.create(MemberProfileApi::class.java), retrofit.create(SocialFeedApi::class.java)))

        val conversations = ConversationRepository(retrofit.create(DirectConversationApi::class.java))

        return SendToViewModel(ConversationServices(directory, conversations,
            outbox(retrofit.create(DirectMessageApi::class.java), conversations)))
    }

    /** Its writes to the disk can end after the test, when [Dispatchers.Main] is no longer set. */
    private fun outbox(api: DirectMessageApi,
        conversations: ConversationRepository = ConversationRepository(unusedApi())) =
        MessageOutboxFixture(CoroutineScope(mainDispatcherRule.dispatcher), folder.root, api)
            .outbox(conversations = conversations)

    /**
     * Answers the lists with empty pages, opens conversation 100 + the member's id, and records each write as
     * « open 3 » or « send 103 NOVEL »; a send to a conversation of [failing] is refused, and one of [unreadable] gets
     * an empty object.
     */
    private class MessagingServer : Interceptor {
        val writes = mutableListOf<String>()
        private var sent = 0L
        val failing = mutableSetOf<Long>()
        val unreadable = mutableSetOf<Long>()

        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            val body = Buffer().also { request.body?.writeTo(it) }.readUtf8()
            val path = request.url.encodedPath
            val (code, answer) = when {
                request.method == "GET" && path.endsWith("/conversations") -> OK to """{"items":[],"nextCursor":null}"""
                request.method == "GET" && path.endsWith("/candidates") -> OK to """{"items":[],"nextCursor":null}"""
                request.method == "POST" && path.endsWith("/conversations") -> OK to open(body)
                request.method == "POST" && path.endsWith("/messages") -> send(path, body)
                else -> NOT_FOUND to "{}"
            }

            return Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("stub")
                .body(answer.toResponseBody("application/json".toMediaType())).build()
        }

        private fun open(body: String): String {
            val member = Regex(""""memberId":(\d+)""").find(body)!!.groupValues[1].toLong()
            writes += "open $member"

            return wireJson.encodeToString(DirectConversationResponse(archived = false, id = 100 + member,
                lastMessage = null, member = DirectMemberResponse(avatarUrl = null, id = member, pseudo = "Membre"),
                muted = false, pinned = false, status = ConversationStatus.ACTIVE, unreadCount = 0))
        }

        private fun send(path: String, body: String): Pair<Int, String> {
            val chat = path.split('/').dropLast(1).last().toLong()
            val kind = Regex(""""kind":"(\w+)"""").find(body)!!.groupValues[1]

            if (chat in failing) return BAD_REQUEST to """{"message":"Indisponible"}"""

            val target = Regex(""""objectId":(\d+)""").find(body)?.groupValues?.get(1)?.takeIf { kind == "POST" }
            writes += listOfNotNull("send $chat $kind", target).joinToString(" ")

            val stored = PendingMessage.from(MessageDraft(text = "ok")).bubble(chat, 1).copy(id = ++sent)

            return OK to if (chat in unreadable) "{}" else wireJson.encodeToString(stored)
        }
    }

    private companion object {
        const val OK = 200
        const val NOT_FOUND = 404
        const val BAD_REQUEST = 400
        const val TIMEOUT = 5_000L
    }
}
