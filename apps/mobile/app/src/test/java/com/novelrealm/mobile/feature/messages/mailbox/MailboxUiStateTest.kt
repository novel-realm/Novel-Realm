package com.novelrealm.mobile.feature.messages.mailbox

import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.UnreadResponse
import com.novelrealm.mobile.core.data.messages.Mailbox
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
    fun theSummaryKeepsTheCountsThePillsShow() {
        val unread = UnreadResponse(archivedCount = 4, requestCount = 3, requestUnreadCount = 1,
            unreadConversationCount = 2, unreadCount = 5)
        val summary = MailboxUiState(Mailbox.Inbox).withSummary(unread).summary

        assertEquals(MailboxSummary(3, true, 2), summary)
    }

    @Test
    fun unreadOnlyShowsTheUnreadRowsAndSeeksTheMissingOnes() {
        val read = DirectConversationResponse(archived = false, id = 1, lastMessage = null,
            member = kenji, muted = false, pinned = false,
            status = ConversationStatus.ACTIVE, unreadCount = 0)
        val unread = read.copy(id = 2, unreadCount = 3)
        val state = MailboxUiState(Mailbox.Inbox, rows = listOf(read, unread), nextPage = NextPage("page-2"),
            unreadOnly = true, summary = MailboxSummary(unreadConversations = 2))

        assertEquals(listOf(unread), state.shownRows)
        assertTrue(state.missesUnread)
        assertFalse(state.copy(nextPage = NextPage()).missesUnread)
        assertFalse(state.copy(unreadOnly = false).missesUnread)
        assertEquals(listOf(read, unread), state.copy(unreadOnly = false).shownRows)
    }

    @Test
    fun anEmptyUnreadFilterCanLookPastTheAutomaticSearchUnlessNoUnreadRemain() {
        val read = DirectConversationResponse(archived = false, id = 1, lastMessage = null,
            member = kenji, muted = false, pinned = false,
            status = ConversationStatus.ACTIVE, unreadCount = 0)
        val state = MailboxUiState(Mailbox.Inbox, rows = listOf(read), nextPage = NextPage("older"),
            loading = false, unreadOnly = true, summary = MailboxSummary(unreadConversations = 1))

        assertTrue(state.shownRows.isEmpty())
        assertTrue(state.canCheckOlder)
        assertTrue(state.copy(summary = null).canCheckOlder)
        assertFalse(state.copy(summary = MailboxSummary()).canCheckOlder)
        assertFalse(state.started(more = true).canCheckOlder)
        assertFalse(state.copy(nextPage = NextPage()).canCheckOlder)
    }

    @Test
    fun aRouteFolderNamesItsFilter() {
        assertEquals(MailboxFilter.All, MailboxFilter.of("Inbox"))
        assertEquals(MailboxFilter.Requests, MailboxFilter.of("Requests"))
        assertEquals(MailboxFilter.Archived, MailboxFilter.of("Archived"))
        assertEquals(Mailbox.Inbox, MailboxFilter.Unread.folder)
    }
}
