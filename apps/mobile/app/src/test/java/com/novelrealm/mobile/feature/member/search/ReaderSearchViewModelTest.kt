package com.novelrealm.mobile.feature.member.search

import com.novelrealm.client.model.CursorPageResponseMemberSuggestionResponse
import com.novelrealm.client.model.ReportReason
import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.model.CursorPageResponseMemberSummaryResponse
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.client.model.MemberSuggestionResponse
import com.novelrealm.mobile.core.data.account.MEMBER_ID
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.readersearch.RecentReaderStore
import com.novelrealm.mobile.core.ui.person.PersonIdentity
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderSearchViewModelTest {
    @get:Rule val main = MainDispatcherRule(StandardTestDispatcher())

    private val recents = RecentReaderStore(InMemorySharedPreferences(), 1)
    private val api = MemberApiFixture { recents.forget(it) }

    private fun viewModel() = ReaderSearchViewModel(SavedStateHandle(), api.relationships, recents)

    private fun suggestion(id: Long) = MemberSuggestionResponse(member = api.reader.copy(id = id, pseudo = "L$id"),
        reason = null)

    @Test
    fun typingWaitsForThePauseThenListsTheMatchesAndClearingReturnsToSuggestions() = runTest {
        api.suggested = listOf(suggestion(2))

        val model = viewModel()
        model.onAction(ReaderSearchAction.Query("N"))
        model.onAction(ReaderSearchAction.Query("Noé"))
        advanceUntilIdle()

        assertEquals(listOf("Noé" to null), api.searches)
        assertEquals(listOf(MEMBER_ID), model.uiState.value.results.rows.map { it.id })

        model.onAction(ReaderSearchAction.Query(""))

        assertTrue(model.uiState.value.idle)
        assertEquals(listOf(2L), model.uiState.value.suggestions.rows.map { it.member.id })
    }

    @Test
    fun mutingAfterAReportRemovesOnlyAutomaticSuggestions() = runTest {
        api.suggested = listOf(suggestion(MEMBER_ID))

        val model = viewModel()
        model.onAction(ReaderSearchAction.Query("Noé"))
        advanceUntilIdle()
        model.onAction(ReaderSearchAction.Opened(PersonIdentity(MEMBER_ID, "Noé", null)))
        api.relationships.report(MEMBER_ID, ReportReason.SPAM)
        advanceUntilIdle()

        assertEquals(listOf(MEMBER_ID), model.uiState.value.suggestions.rows.map { it.member.id })

        api.relationships.change(MEMBER_ID, MemberCommand.Mute)
        advanceUntilIdle()

        assertTrue(model.uiState.value.suggestions.rows.isEmpty())
        assertEquals(listOf(MEMBER_ID), model.uiState.value.results.rows.map { it.id })
        assertEquals(listOf(MEMBER_ID), model.uiState.value.recents.map { it.id })
    }

    @Test
    fun aDismissedSuggestionLeavesWithoutAnUndoNotice() = runTest {
        api.suggested = listOf(suggestion(2), suggestion(3), suggestion(4))

        val model = viewModel()
        advanceUntilIdle()

        model.onAction(ReaderSearchAction.Dismiss(3))
        advanceUntilIdle()

        assertEquals(listOf(2L, 4L), model.uiState.value.suggestions.rows.map { it.member.id })
        assertTrue(model.uiState.value.notices.isEmpty())
        assertTrue(model.uiState.value.busy.isEmpty())
        assertEquals(listOf(3L to true), api.dismissals)
    }

    @Test
    fun theSuggestionsGoOnUnderThoseStillSuggestedAfterAFollowAndADismissal() = runTest {
        val cursors = mutableListOf<String?>()
        api.suggestionPage = { cursor ->
            cursors += cursor

            if (cursor == null) CursorPageResponseMemberSuggestionResponse((1L..4L).map(::suggestion), "4")
                else CursorPageResponseMemberSuggestionResponse(listOf(suggestion(5)), null)
        }

        val model = viewModel()
        advanceUntilIdle()
        model.onAction(ReaderSearchAction.Follow(1))
        model.onAction(ReaderSearchAction.Dismiss(2))
        advanceUntilIdle()

        model.onAction(ReaderSearchAction.More)
        advanceUntilIdle()

        assertEquals(listOf(null, "2"), cursors)
        assertEquals(listOf(1L, 3L, 4L, 5L), model.uiState.value.suggestions.rows.map { it.member.id })
    }

    @Test
    fun theResultsOfAnotherSearchLeaveWhenTheNewOneFails() = runTest {
        val model = viewModel()
        model.onAction(ReaderSearchAction.Query("N"))
        advanceUntilIdle()

        api.searchPage = { _, _ -> throw IOException("offline") }
        model.onAction(ReaderSearchAction.Refresh)
        advanceUntilIdle()
        assertEquals(listOf(MEMBER_ID), model.uiState.value.results.rows.map { it.id })
        assertNotNull(model.uiState.value.results.refreshError)

        model.onAction(ReaderSearchAction.Query("Nz"))
        advanceUntilIdle()

        assertTrue(model.uiState.value.results.rows.isEmpty())
        assertNull(model.uiState.value.results.refreshError)
    }

    @Test
    fun aReaderDismissedOnAnotherScreenLeavesTheSuggestionsWithoutANotice() = runTest {
        api.suggested = listOf(suggestion(2), suggestion(3))

        val model = viewModel()
        advanceUntilIdle()

        api.relationships.dismiss(3)
        advanceUntilIdle()

        assertEquals(listOf(2L), model.uiState.value.suggestions.rows.map { it.member.id })
        assertTrue(model.uiState.value.notices.isEmpty())
    }

    @Test
    fun followingFromTheResultsFlipsThePillAndAnOpenedReaderBecomesRecent() = runTest {
        val model = viewModel()
        model.onAction(ReaderSearchAction.Query("Noé"))
        advanceUntilIdle()

        model.onAction(ReaderSearchAction.Follow(MEMBER_ID))
        advanceUntilIdle()
        model.onAction(ReaderSearchAction.Opened(PersonIdentity(MEMBER_ID, "Noé", null)))

        assertEquals(MemberRelationStatus.FOLLOWING, model.uiState.value.results.rows.single().relation)
        assertEquals(listOf(MEMBER_ID), recents.read().map { it.id })
    }

    @Test
    fun anUnavailableProfileLeavesTheSuggestionsSearchResultsAndRecents() = runTest {
        api.suggested = listOf(suggestion(MEMBER_ID))

        val model = viewModel()
        model.onAction(ReaderSearchAction.Opened(PersonIdentity(MEMBER_ID, "Noé", null)))
        model.onAction(ReaderSearchAction.Query("Noé"))
        advanceUntilIdle()

        api.relationships.profileUnavailable(MEMBER_ID)
        advanceUntilIdle()

        assertTrue(model.uiState.value.suggestions.rows.isEmpty())
        assertTrue(model.uiState.value.results.rows.isEmpty())
        assertTrue(model.uiState.value.recents.isEmpty())
        assertTrue(recents.read().isEmpty())
    }

    @Test
    fun aBlockDuringSearchClearsTheShortcutAndKeepsTheLateResultOut() = runTest {
        val answer = CompletableDeferred<CursorPageResponseMemberSummaryResponse>()
        api.searchPage = { _, _ -> answer.await() }
        api.suggested = listOf(suggestion(MEMBER_ID), suggestion(3))

        val model = viewModel()
        model.onAction(ReaderSearchAction.Opened(PersonIdentity(MEMBER_ID, "Noé", null)))
        model.onAction(ReaderSearchAction.Query("Noé"))
        advanceUntilIdle()

        api.relationships.change(MEMBER_ID, MemberCommand.Block)
        advanceUntilIdle()
        answer.complete(CursorPageResponseMemberSummaryResponse(listOf(api.reader), null))
        advanceUntilIdle()

        assertTrue(model.uiState.value.results.rows.isEmpty())
        assertEquals(listOf(3L), model.uiState.value.suggestions.rows.map { it.member.id })
        assertTrue(model.uiState.value.recents.isEmpty())
        assertTrue(recents.read().isEmpty())
    }

    @Test
    fun clearingTheRecentsCanBeUndone() = runTest {
        val model = viewModel()
        model.onAction(ReaderSearchAction.Opened(PersonIdentity(5, "Lea", null)))
        model.onAction(ReaderSearchAction.ClearRecents)
        advanceUntilIdle()

        assertTrue(model.uiState.value.recents.isEmpty())

        model.onAction(ReaderSearchAction.NoticeHandled(model.uiState.value.notices.single().id, undo = true))

        assertEquals(listOf(5L), model.uiState.value.recents.map { it.id })
    }
}
