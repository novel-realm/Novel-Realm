package com.novelrealm.mobile.feature.messages.thread

import com.novelrealm.client.api.DirectConversationApi
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import com.novelrealm.mobile.testing.ServerStub
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class ConversationSignalsTest {
    @Test
    fun aVisibleRequestIsReadPrivatelyBeforeAcceptance() = runTest {
        val server = ServerStub("")
        val chat = DirectConversationResponse(archived = false, id = 8, lastMessage = null,
            member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Peer"), muted = false, pinned = false,
            status = ConversationStatus.INCOMING_REQUEST, unreadCount = 1)
        var state = ConversationUiState(chat = chat)
        val updates = ConversationUpdates({ state }) { state = it(state) }
        val signals = ConversationSignals(updates, repository(server), this)

        signals.resume()
        signals.read(37)
        assertEquals("""{"messageId":37}""", server.body())

        state = state.copy(chat = chat.copy(status = ConversationStatus.ACTIVE))
        signals.read(37)
        assertEquals("PUT /api/messaging/conversations/8/read", server.line())
        assertEquals("""{"messageId":37}""", server.body())

        signals.pause()
        signals.read(38)
        assertEquals("""{"messageId":37}""", server.body())
    }

    private fun repository(server: ServerStub): ConversationRepository {
        val retrofit = Retrofit.Builder().baseUrl("http://localhost/")
            .client(OkHttpClient.Builder().addInterceptor(server).build())
            .addConverterFactory(Json.asConverterFactory("application/json".toMediaType()))
            .build()
        return ConversationRepository(retrofit.create(DirectConversationApi::class.java))
    }
}
