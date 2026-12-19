package com.novelrealm.mobile.feature.settings.blocked

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.model.CursorPageResponseMemberSummaryResponse
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.mobile.core.network.ApiErrorKind
import com.novelrealm.mobile.core.data.account.MEMBER_ID
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class BlockedMembersViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val api = MemberApiFixture()

    private fun BlockedMembersViewModel.ids() = uiState.value.members.map { it.id }

    private fun shownList() = BlockedMembersViewModel(api.relationships).apply { onAction(BlockedMembersAction.Load) }

    @Test
    fun unblockingTakesTheRowAwayWithoutANoticeAndSurvivesReload() = runTest {
        api.blocked = true

        val list = shownList()
        assertEquals(listOf(MEMBER_ID), list.ids())

        list.onAction(BlockedMembersAction.Restore(list.uiState.value.members.single()))
        assertEquals(emptyList<Long>(), list.ids())
        assertFalse(api.blocked)

        assertTrue(list.uiState.value.notices.isEmpty())

        list.onAction(BlockedMembersAction.Load)

        assertTrue(list.ids().isEmpty())
        assertFalse(list.uiState.value.loading)
        assertNull(list.uiState.value.error)
    }

    @Test
    fun restoringMutedContentLeavesTheFollowIntact() = runTest {
        api.muted = true
        api.relation = MemberRelationStatus.FOLLOWING

        val list = BlockedMembersViewModel(api.relationships, SavedStateHandle(mapOf("muted" to true)))
        list.onAction(BlockedMembersAction.Load)
        assertEquals(listOf(MEMBER_ID), list.ids())

        list.onAction(BlockedMembersAction.Restore(list.uiState.value.members.single()))
        list.onAction(BlockedMembersAction.Load)

        assertTrue(list.ids().isEmpty())
        assertFalse(api.muted)
        assertEquals(MemberRelationStatus.FOLLOWING, api.relation)
    }

    @Test
    fun unmutingOnAPagedListDoesNotSkipTheNextMember() = runTest {
        api.muted = true

        val next = api.reader.copy(id = 9)
        api.mutedPage = { cursor ->
            when {
                cursor != null -> CursorPageResponseMemberSummaryResponse(emptyList(), null)
                api.muted -> CursorPageResponseMemberSummaryResponse(listOf(api.reader), "more")
                else -> CursorPageResponseMemberSummaryResponse(listOf(next), null)
            }
        }

        val list = BlockedMembersViewModel(api.relationships, SavedStateHandle(mapOf("muted" to true)))
        list.onAction(BlockedMembersAction.Load)
        list.onAction(BlockedMembersAction.Restore(list.uiState.value.members.single()))

        assertEquals(listOf(next.id), list.ids())
        assertNull(list.uiState.value.cursor)
    }

    @Test
    fun aRefusedUnblockPutsTheRowBackAndReportsTheFailureOnce() = runTest {
        api.blocked = true
        api.unblockFailure = IOException("offline")

        val list = shownList()

        list.onAction(BlockedMembersAction.Restore(list.uiState.value.members.single()))

        assertEquals(listOf(MEMBER_ID), list.ids())
        assertTrue(api.blocked)

        val notice = list.uiState.value.notices.single()

        assertEquals(ApiErrorKind.Connection, notice.error.kind)
        list.onAction(BlockedMembersAction.NoticeHandled(notice.id))
        assertTrue(list.uiState.value.notices.isEmpty())
    }

    @Test
    fun theListShownAgainLeavesOutAMemberUnblockedElsewhere() = runTest {
        api.blocked = true

        val list = shownList()

        api.blocked = false
        list.onAction(BlockedMembersAction.Load)

        assertEquals(emptyList<Long>(), list.ids())
    }

    @Test
    fun aListWithoutBlockedMembersEndsItsLoadingEmpty() = runTest {
        val list = shownList()

        assertEquals(emptyList<Long>(), list.ids())
        assertFalse(list.uiState.value.loading)
        assertNull(list.uiState.value.error)
    }
}
