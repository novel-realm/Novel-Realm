package com.novelrealm.mobile.feature.messages.mailbox

import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.mobile.core.data.messagecache.CachedInbox
import com.novelrealm.mobile.core.data.messages.Mailbox
import com.novelrealm.mobile.core.designsystem.text.UiText
import java.time.Instant
import com.novelrealm.mobile.core.ui.paging.NextPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MailboxUiStateTest {
    private val kenji = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Kenji")
    private val now = Instant.parse("2026-12-06T10:00:00Z")

    @Test
    fun typingLastsUntilItsExpiryOrItsEnd() {
        val state = MailboxUiState(Mailbox.Inbox).withTyping(5, now.plusSeconds(6))

        assertTrue(state.typing(5, now))
        assertFalse(state.typing(5, now.plusSeconds(7)))
        assertFalse(state.withTyping(5, null).typing(5, now))
        assertFalse(state.typing(6, now))
    }

    @Test
    fun aConversationReadFromTheListLeavesTheUnreadFilterAtOnce() {
        val unread = DirectConversationResponse(archived = false, id = 1, lastMessage = null,
            member = kenji, muted = false, pinned = false,
            status = ConversationStatus.ACTIVE, unreadCount = 3)
        val other = unread.copy(id = 2)
        val state = MailboxUiState(Mailbox.Unread, rows = listOf(unread, other), nextPage = NextPage("older"),
            loading = false)

        assertEquals(listOf(other), state.markedRead(1).shownRows)
        assertEquals(2, state.copy(folder = Mailbox.Inbox).markedRead(1).shownRows.size)
        assertTrue(state.markedRead(1).markedRead(2).canCheckOlder)
        assertFalse(state.started(more = true).canCheckOlder)
        assertFalse(state.copy(nextPage = NextPage()).canCheckOlder)
    }

    @Test
    fun aSearchThatFailsShowsNoRowOfAnotherSearch() {
        val offline = UiText.Raw("Offline")
        val chat = DirectConversationResponse(archived = false, id = 1, lastMessage = null, member = kenji,
            muted = false, pinned = false, status = ConversationStatus.ACTIVE, unreadCount = 0)
        val listed = MailboxUiState(Mailbox.Inbox).loaded(false, listOf(chat), null)

        assertEquals(listOf(chat), listed.started(more = false).failed(more = false, offline).rows)

        val searched = listed.copy(query = "zzz").started(more = false).failed(more = false, offline)
        assertEquals(emptyList<DirectConversationResponse>(), searched.rows)
        assertEquals(offline, searched.error)
    }

    @Test
    fun theInboxKeptOnTheDeviceStandsInOnlyWhereTheServerDidNotAnswer() {
        val chat = DirectConversationResponse(archived = false, id = 1, lastMessage = null, member = kenji,
            muted = false, pinned = false, status = ConversationStatus.ACTIVE, unreadCount = 0)
        val inbox = CachedInbox(listOf(chat), "older")
        val offline = MailboxUiState(Mailbox.Inbox).failed(more = false, UiText.Raw("Offline"))

        assertEquals(listOf(chat), offline.standingIn(inbox).rows)
        assertEquals("older", offline.standingIn(inbox).nextPage.cursor)
        assertTrue(offline.copy(query = "zzz").standingIn(inbox).rows.isEmpty())
        assertTrue(MailboxUiState(Mailbox.Inbox).loaded(false, emptyList(), null).standingIn(inbox).rows.isEmpty())
    }

    @Test
    fun aRouteFolderNamesItsFilter() {
        assertEquals(MailboxFilter.All, MailboxFilter.of("Inbox"))
        assertEquals(MailboxFilter.Requests, MailboxFilter.of("Requests"))
        assertEquals(MailboxFilter.Archived, MailboxFilter.of("Archived"))
        assertEquals(MailboxFilter.Unread, MailboxFilter.of("Unread"))
    }
}
