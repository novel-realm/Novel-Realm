package com.novelrealm.mobile.feature.member.lists

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.api.MemberFollowApi
import com.novelrealm.client.api.MemberSafetyApi
import com.novelrealm.client.api.MemberSuggestionApi
import com.novelrealm.client.model.CursorPageResponseMemberSuggestionResponse
import com.novelrealm.client.model.CursorPageResponseMemberSummaryResponse
import com.novelrealm.client.model.FollowRequestSummaryResponse
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.client.model.MemberSummaryResponse
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.account.MemberListTab
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.noticequeue.MemberFeedback
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MemberListViewModelTest {
    @get:Rule val main = MainDispatcherRule(StandardTestDispatcher())

    private var rows = listOf(member(2, "Lea"), member(3, "Marc"))
    private val queries = mutableListOf<String?>()
    private val writes = mutableListOf<String>()

    private val follows = object : MemberFollowApi by unusedApi() {
        override suspend fun followers(id: Long, q: String?, cursor: String?, limit: Int?) = page(q)

        override suspend fun requests(q: String?, cursor: String?, limit: Int?) = page(q)

        override suspend fun following(id: Long, q: String?, cursor: String?, limit: Int?) = page(q)

        override suspend fun requestSummary() = FollowRequestSummaryResponse(emptyList(), rows.size.toLong(), 0)

        override suspend fun removeFollower(memberId: Long) {
            writes += "remove $memberId"
        }

        override suspend fun accept(memberId: Long) {
            writes += "accept $memberId"
            rows = rows.filterNot { it.id == memberId }
        }

        override suspend fun refuse(memberId: Long) {
            writes += "refuse $memberId"
        }
    }

    private val suggestions = object : MemberSuggestionApi by unusedApi() {
        override suspend fun suggestions(cursor: String?, limit: Int?) =
            CursorPageResponseMemberSuggestionResponse(emptyList(), null)
    }

    private val safety = object : MemberSafetyApi by unusedApi() {
        override suspend fun block(memberId: Long) {
            writes += "block $memberId"
            rows = rows.filterNot { it.id == memberId }
        }

        override suspend fun mute(memberId: Long) {
            writes += "mute $memberId"
        }

        override suspend fun unmute(memberId: Long) {
            writes += "unmute $memberId"
        }
    }

    private val relationships = RelationshipRepository(follows, safety, suggestions)

    private fun page(q: String?): CursorPageResponseMemberSummaryResponse {
        queries += q

        val matches = rows.filter { q.isNullOrEmpty() || it.pseudo.startsWith(q) }

        return CursorPageResponseMemberSummaryResponse(matches, null)
    }

    private fun viewModel(tab: MemberListTab, owner: Boolean = true) = MemberListViewModel(
        MemberListPage(1, tab, owner).savedIn(SavedStateHandle()),
        relationships,
        SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() }),
    )

    @Test
    fun aRemovedFollowerLeavesAtOnceAndTheServerHearsOnlyOnceTheNoticeEnds() = runTest {
        val model = viewModel(MemberListTab.Followers)
        advanceUntilIdle()

        model.onAction(MemberListAction.RemoveFollower(2))
        advanceUntilIdle()

        val notice = model.uiState.value.removals.single().notice

        assertEquals(listOf(3L), model.uiState.value.rows.map { it.id })
        assertEquals(UiText.Resource(R.string.member_follower_removed_message, listOf("Lea")), notice.message)
        assertTrue(writes.isEmpty())

        model.onAction(MemberListAction.NoticeHandled(notice.id, undo = false))
        advanceUntilIdle()

        assertEquals(listOf("remove 2"), writes)
    }

    @Test
    fun undoingARefusalPutsTheRequestBackAndSendsNothing() = runTest {
        val model = viewModel(MemberListTab.Received)
        advanceUntilIdle()

        model.onAction(MemberListAction.Answer(3, accept = false))
        advanceUntilIdle()
        model.onAction(MemberListAction.NoticeHandled(model.uiState.value.removals.single().notice.id, undo = true))
        advanceUntilIdle()

        assertEquals(listOf(2L, 3L), model.uiState.value.rows.map { it.id })
        assertTrue(writes.isEmpty())
    }

    @Test
    fun anAcceptedRequestLeavesTheListAndTheCountFollows() = runTest {
        val model = viewModel(MemberListTab.Received)
        advanceUntilIdle()

        model.onAction(MemberListAction.Answer(2, accept = true))
        advanceUntilIdle()

        assertEquals(listOf(3L), model.uiState.value.rows.map { it.id })
        assertTrue(model.uiState.value.notices.isEmpty())
        assertEquals(1L, model.uiState.value.summary?.received)
    }

    @Test
    fun aRequestAnsweredInTheInboxLeavesTheListAndTheCountFollows() = runTest {
        val model = viewModel(MemberListTab.Received)
        advanceUntilIdle()

        relationships.change(2, MemberCommand.Accept)
        advanceUntilIdle()

        assertEquals(listOf(3L), model.uiState.value.rows.map { it.id })
        assertEquals(1L, model.uiState.value.summary?.received)
    }

    @Test
    fun aSuggestionThatFailedJoinsTheNoticesOfTheList() = runTest {
        val model = viewModel(MemberListTab.Following)
        val failure = MemberFeedback(ApiResult.Error(null, "offline"))
        advanceUntilIdle()

        model.onAction(MemberListAction.SuggestionFailed(failure))
        advanceUntilIdle()

        assertEquals(listOf(failure), model.uiState.value.notices)
    }

    @Test
    fun aBlockOnAnotherScreenDropsTheMemberFromListsAndRefreshesTheRequestCount() = runTest {
        val following = viewModel(MemberListTab.Following)
        val received = viewModel(MemberListTab.Received)
        advanceUntilIdle()

        relationships.change(2, MemberCommand.Block)
        advanceUntilIdle()

        assertEquals(listOf(3L), following.uiState.value.rows.map { it.id })
        assertEquals(listOf(3L), received.uiState.value.rows.map { it.id })
        assertEquals(1L, received.uiState.value.summary?.received)
        assertEquals(listOf("block 2"), writes)
    }

    @Test
    fun mutingKeepsTheFollowAndTheRowWithoutAnUndoNotice() = runTest {
        val model = viewModel(MemberListTab.Followers)
        advanceUntilIdle()

        model.onAction(MemberListAction.Mute(2))
        advanceUntilIdle()

        assertEquals(listOf(2L, 3L), model.uiState.value.rows.map { it.id })
        assertTrue(model.uiState.value.notices.isEmpty())
        assertEquals(listOf("mute 2"), writes)
        assertTrue(model.uiState.value.rows.first().muted)

        model.onAction(MemberListAction.Mute(2, muted = false))
        advanceUntilIdle()

        assertEquals(listOf("mute 2", "unmute 2"), writes)
        assertEquals(false, model.uiState.value.rows.first().muted)
    }

    @Test
    fun theFilterReachesTheServerAndOnlyTheOwnersFollowingCarriesSuggestions() = runTest {
        val following = viewModel(MemberListTab.Following)
        val visited = viewModel(MemberListTab.Following, owner = false)
        following.onAction(MemberListAction.Filter("Ma"))
        advanceUntilIdle()

        assertEquals(listOf(3L), following.uiState.value.page.rows.map { it.id })
        assertTrue("Ma" in queries)
        assertTrue(following.uiState.value.suggestions?.loaded == true)
        assertNull(visited.uiState.value.suggestions)
    }

    private companion object {
        fun member(id: Long, pseudo: String) = MemberSummaryResponse(avatarUrl = null, bio = null, followsYou = true,
            id = id, privateProfile = false, pseudo = pseudo, relation = MemberRelationStatus.NONE)
    }
}
