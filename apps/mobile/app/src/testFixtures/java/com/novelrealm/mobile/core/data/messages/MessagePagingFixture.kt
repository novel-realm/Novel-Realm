package com.novelrealm.mobile.core.data.messages

import com.novelrealm.client.api.DirectConversationApi
import com.novelrealm.client.api.DirectConversationApi.FilterConversations
import com.novelrealm.client.api.MessagingCandidateApi
import com.novelrealm.client.model.CursorPageResponseDirectConversationResponse
import com.novelrealm.client.model.CursorPageResponseMessagingCandidateResponse
import com.novelrealm.client.model.DirectConversationRequest
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessagingCandidateResponse
import com.novelrealm.client.model.MessagingReach
import com.novelrealm.client.model.PreferencesRequest
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException

/** Two overlapping pages of recipients or conversations, with a connection failure on the second page. */
class MessagePagingFixture {
    val requestedMembers = mutableListOf<Long>()
    val cursors = mutableListOf<String?>()
    var chats = emptyList<DirectConversationResponse>()
    var beforeFirst: suspend () -> Unit = {}
    var beforeAppend: suspend () -> Unit = { throw IOException("offline") }
    var beforeUpdate: suspend () -> Unit = {}
    var open: suspend (Long) -> DirectConversationResponse = { throw IOException("offline") }

    private val recipients = listOf(candidate(2, "Margaux"), candidate(3, "Kenji"))
    private val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
    private val relationships = RelationshipRepository(unusedApi(), unusedApi(), unusedApi())

    private val candidates = object : MessagingCandidateApi by unusedApi<MessagingCandidateApi>() {
        override suspend fun candidates(q: String?, cursor: String?, limit: Int?):
            CursorPageResponseMessagingCandidateResponse {
            val people = if (q.isNullOrEmpty()) recipients else recipients.filter { it.member.pseudo.startsWith(q) }
            val (items, next) = page(people, cursor)

            return CursorPageResponseMessagingCandidateResponse(items, next)
        }

        override suspend fun candidate(memberId: Long): MessagingCandidateResponse {
            requestedMembers += memberId

            throw IOException("offline")
        }
    }

    private val inbox = object : DirectConversationApi by unusedApi<DirectConversationApi>() {
        override suspend fun conversations(filter: FilterConversations?, q: String?, cursor: String?, limit: Int?):
            CursorPageResponseDirectConversationResponse {
            if (chats.isEmpty()) {
                beforeFirst()

                return CursorPageResponseDirectConversationResponse(emptyList(), null)
            }

            val (items, next) = page(chats, cursor)

            return CursorPageResponseDirectConversationResponse(items, next)
        }

        override suspend fun callOpen(directConversationRequest: DirectConversationRequest) =
            open(directConversationRequest.memberId)

        override suspend fun update(id: Long, preferencesRequest: PreferencesRequest): DirectConversationResponse {
            beforeUpdate()

            return chats.first { it.id == id }
        }
    }

    val directory = MessageDirectoryRepository(candidates, unusedApi(), relationships, unusedApi(), session,
        MemberRepository(unusedApi(), unusedApi()))
    val conversations = ConversationRepository(inbox)
    val messages = MessageRepository(unusedApi(), unusedApi())

    private suspend fun <T> page(rows: List<T>, cursor: String?): Pair<List<T>, String?> {
        cursors += cursor

        if (cursor == null) beforeFirst() else beforeAppend()

        return if (cursor == null && rows.size > 1) rows.take(1) to "second" else rows to null
    }

    private fun candidate(id: Long, name: String) = MessagingCandidateResponse(null, null, null, true, false,
        DirectMemberResponse(avatarUrl = null, id = id, pseudo = name), MessagingReach.OPEN)
}
