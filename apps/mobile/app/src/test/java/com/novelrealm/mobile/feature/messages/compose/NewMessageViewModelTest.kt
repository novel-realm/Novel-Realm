package com.novelrealm.mobile.feature.messages.compose

import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessagingCandidateResponse
import com.novelrealm.client.model.MessagingReach
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messages.MessagePagingFixture
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NewMessageViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val margaux = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux")
    private val kenji = DirectMemberResponse(avatarUrl = null, id = 3, pseudo = "Kenji")
    private val recent = DirectConversationResponse(archived = false, id = 9, lastMessage = null,
        member = margaux, muted = false, pinned = false,
        status = ConversationStatus.ACTIVE, unreadCount = 0)

    private fun candidate(member: DirectMemberResponse, reach: MessagingReach) =
        MessagingCandidateResponse(null, null, null, true, false, member, reach)

    @Test
    fun aFailedAppendKeepsThePeopleAndRetriesOnlyItsCursor() = runTest {
        val pages = MessagePagingFixture()
        val model = NewMessageViewModel(pages.directory, pages.conversations)
        model.onAction(NewMessageAction.More)

        val failed = model.uiState.value
        assertEquals(listOf(margaux), failed.candidates.map { it.member })
        assertNull(failed.error)
        assertTrue(failed.nextPage.canStart(retry = true))

        pages.beforeAppend = {}
        model.onAction(NewMessageAction.More)
        assertEquals(listOf(null, "second"), pages.cursors)

        model.onAction(NewMessageAction.RetryMore)
        assertEquals(listOf(null, "second", "second"), pages.cursors)
        assertEquals(listOf(margaux, kenji), model.uiState.value.candidates.map { it.member })
        assertFalse(model.uiState.value.nextPage.showFooter)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun changingTheSearchCancelsTheAppendAndClearsItsFooter() = runTest {
        val pages = MessagePagingFixture()
        val pending = CompletableDeferred<Unit>()
        pages.beforeAppend = { pending.await() }

        val model = NewMessageViewModel(pages.directory, pages.conversations)
        model.onAction(NewMessageAction.More)
        assertTrue(model.uiState.value.nextPage.loading)

        model.onAction(NewMessageAction.Search("Ken"))
        pending.complete(Unit)
        advanceUntilIdle()

        val state = model.uiState.value
        assertEquals(listOf(kenji), state.candidates.map { it.member })
        assertFalse(state.nextPage.showFooter)
        assertNull(state.nextPage.cursor)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun thePeopleFoundStayWhileTheMemberTypesAndLeaveWhenTheNextSearchFails() = runTest {
        val pages = MessagePagingFixture()
        val model = NewMessageViewModel(pages.directory, pages.conversations)

        model.onAction(NewMessageAction.Search("K"))
        assertEquals(emptyList<MessagingCandidateResponse>(), model.uiState.value.candidates)
        advanceUntilIdle()

        model.onAction(NewMessageAction.Search("Ke"))
        assertEquals("K", model.uiState.value.found)
        assertEquals(listOf(kenji), model.uiState.value.candidates.map { it.member })
        advanceUntilIdle()
        assertEquals("Ke", model.uiState.value.found)

        pages.beforeFirst = { throw IOException("offline") }
        model.onAction(NewMessageAction.Search("Kez"))
        advanceUntilIdle()

        assertEquals(emptyList<MessagingCandidateResponse>(), model.uiState.value.candidates)
        assertNotNull(model.uiState.value.error)
    }

    @Test
    fun recentsComeFirstAndNobodyShowsTwice() {
        val state = NewMessageUiState(recents = listOf(recent), candidates = listOf(
            candidate(margaux, MessagingReach.OPEN), candidate(kenji, MessagingReach.REQUEST)))

        assertEquals(listOf("header-recent", "person-2", "header-following", "person-3"),
            state.rows().map { it.key })
        assertEquals(9L, (state.rows()[1] as NewMessageRow.Person).conversationId)
    }

    @Test
    fun aFormerMemberNeverAppearsAsARecipientEvenWithStaleDetails() {
        val former = recent.copy(member = margaux.copy(deleted = true))
        val state = NewMessageUiState(recents = listOf(former),
            recentDetails = mapOf(margaux.id to candidate(margaux, MessagingReach.OPEN)))

        assertTrue(state.rows().isEmpty())
    }

    @Test
    fun aConversationClosedByTheOtherMemberIsNotARecentRecipient() = runTest {
        val pages = MessagePagingFixture()
        val zoe = DirectMemberResponse(avatarUrl = null, id = 4, pseudo = "Zoé")
        pages.chats = listOf(recent.copy(closed = true, member = zoe))

        val state = NewMessageViewModel(pages.directory, pages.conversations).uiState.value

        assertEquals(pages.chats, state.recents)
        assertTrue(state.recentDetails.isEmpty())
        assertFalse(state.rows().any { it.key == "person-4" })
    }

    @Test
    fun aSearchShowsOnlyItsResults() {
        val state = NewMessageUiState(query = "ken", recents = listOf(recent),
            candidates = listOf(candidate(kenji, MessagingReach.OPEN)))

        assertEquals(listOf("person-3"), state.rows().map { it.key })
    }

    @Test
    fun theLineSaysWhereTheMessageGoesBeforeTheRelation() {
        val open = NewMessageRow.Person(2, "Margaux", null, 0, reach = MessagingReach.OPEN)
        val request = open.copy(reach = MessagingReach.REQUEST, following = true)
        val closed = open.copy(reach = MessagingReach.CLOSED, followsYou = true)

        assertNull(open.line)
        assertEquals(UiText.Resource(R.string.messages_compose_request_delivery_state), request.line)
        assertTrue(request.toRequests)
        assertEquals(UiText.Resource(R.string.messages_compose_cannot_receive_state), closed.line)
        assertFalse(closed.enabled)

        val pending = open.copy(reach = MessagingReach.PENDING, following = true)
        assertEquals(UiText.Resource(R.string.messages_compose_request_pending_state), pending.line)
        assertTrue(pending.enabled)
    }

    @Test
    fun theLineNamesTheRelationThenFallsBackOnTheBio() {
        val person = NewMessageRow.Person(2, "Margaux", null, 0, bio = " Team Sunny ", reach = MessagingReach.OPEN)

        assertEquals(UiText.Resource(R.string.messages_compose_mutual_follow_state),
            person.copy(following = true, followsYou = true).line)
        assertEquals(UiText.Resource(R.string.messages_compose_follows_you_state), person.copy(followsYou = true).line)
        assertEquals(UiText.Resource(R.string.messages_compose_following_state), person.copy(following = true).line)
        assertEquals(UiText.Raw("Team Sunny"), person.line)
    }

    @Test
    fun aRecentReadsLikeAFollowedPersonOnceItsDetailsArrive() {
        val details = MessagingCandidateResponse("Team Sunny", null, 9, true, true, margaux, MessagingReach.CLOSED)
        val state = NewMessageUiState(recents = listOf(recent), recentDetails = mapOf(margaux.id to details))
        val row = state.rows()[1] as NewMessageRow.Person

        assertEquals("Team Sunny", row.bio)
        assertEquals(9L, row.conversationId)
        assertFalse(row.enabled)
    }
}
