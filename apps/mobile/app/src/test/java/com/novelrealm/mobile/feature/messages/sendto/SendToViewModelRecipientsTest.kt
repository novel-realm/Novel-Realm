package com.novelrealm.mobile.feature.messages.sendto

import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.MessagingReach
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxFixture
import com.novelrealm.mobile.core.data.messages.ConversationServices
import com.novelrealm.mobile.core.data.messages.MessagePagingFixture
import com.novelrealm.mobile.core.data.sendto.SendItem
import com.novelrealm.mobile.core.data.sendto.SendStart
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SendToViewModelRecipientsTest {
    @get:Rule val main = MainDispatcherRule()
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun sharingOnlyChecksPeopleMissingFromTheCurrentDirectoryPage() = runTest {
        val pages = MessagePagingFixture()
        val outbox = MessageOutboxFixture(backgroundScope, folder.root, unusedApi()).outbox()
        val model = SendToViewModel(ConversationServices(pages.directory, pages.conversations, outbox))
        val book = MessageShareResponse(null, null, null, null, null, 5, null, "Dracula", null, null, false, false)
        val open = SendToAction.Open(SendItem.Share(book), SendStart.Destinations())
        val chat = DirectConversationResponse(archived = false, id = 8, lastMessage = null,
            member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux"), muted = false, pinned = false,
            status = ConversationStatus.ACTIVE, unreadCount = 0)

        pages.chats = listOf(chat)
        model.onAction(open)

        val recent = model.uiState.value.recents.single()
        assertEquals(emptyList<Long>(), pages.requestedMembers)
        assertEquals(MessagingReach.OPEN, recent.reach)
        assertEquals(chat.id, recent.conversationId)

        model.onAction(SendToAction.Close)
        pages.chats = listOf(chat.copy(id = 9, member = chat.member.copy(id = 3, pseudo = "Kenji")))
        model.onAction(open)

        assertEquals(listOf(3L), pages.requestedMembers)
        assertEquals(listOf(3L, 2L), model.uiState.value.faces().map { it.id })
    }
}
