package com.novelrealm.mobile.feature.settings.blocked

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.MemberSummaryResponse
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.account.Restriction
import com.novelrealm.mobile.core.data.paging.ListSlice
import com.novelrealm.mobile.core.data.paging.READ_AGAIN_ROWS
import com.novelrealm.mobile.core.data.paging.readAgain
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.map
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.noticequeue.MemberFeedback
import com.novelrealm.mobile.core.ui.paging.NextPage
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Restores members in tap order and puts a row back if its request fails. */
class BlockedMembersViewModel(private val relationships: RelationshipRepository,
    handle: SavedStateHandle = SavedStateHandle()) : ViewModel() {
    private val muted = handle.get<Boolean>("muted") == true
    private val state = MutableStateFlow(BlockedMembersUiState(muted = muted))
    val uiState: StateFlow<BlockedMembersUiState> = state.asStateFlow()
    private var changes: Job? = null
    private var read: Job? = null

    init {
        val restriction = if (muted) Restriction.Mute else Restriction.Block

        viewModelScope.launch {
            relationships.restrictionChanges.filter { it.restriction == restriction && !it.active }.collect { change ->
                state.update { it.copy(members = it.members.filterNot { member -> member.id == change.memberId }) }
            }
        }
    }

    fun onAction(action: BlockedMembersAction) {
        when (action) {
            BlockedMembersAction.More -> more(retry = false)
            BlockedMembersAction.RetryMore -> more(retry = true)
            BlockedMembersAction.Load -> load()
            is BlockedMembersAction.Restore -> restoreMember(action.member)
            is BlockedMembersAction.NoticeHandled -> state.update { current ->
                current.copy(notices = current.notices.filterNot { it.id == action.id })
            }
        }
    }

    private fun load() {
        read?.cancel()
        state.update { it.copy(loading = true, error = null, nextPage = NextPage(it.nextPage.cursor)) }

        val pending = changes
        read = viewModelScope.launch {
            pending?.join()

            val rows = state.value.members.size.coerceAtMost(READ_AGAIN_ROWS)

            when (val result = readAgain(MemberSummaryResponse::id, ::slice) { it.size >= rows }) {
                is ApiResult.Error -> state.update { it.copy(loading = false, error = result) }
                is ApiResult.Success -> state.update { it.showing(result.data) }
            }
        }
    }

    private suspend fun slice(cursor: String?): ApiResult<ListSlice<MemberSummaryResponse, String>> =
        relationships.restricted(cursor, muted).map { ListSlice(it.items, it.nextCursor) }

    private fun more(retry: Boolean) {
        val page = state.value.nextPage

        if (state.value.loading || !page.canStart(retry)) return

        state.update { it.copy(nextPage = page.started()) }

        val pending = changes
        read = viewModelScope.launch {
            pending?.join()

            when (val result = slice(page.cursor)) {
                is ApiResult.Error -> state.update { it.copy(nextPage = page.failed(result.toUiText())) }
                is ApiResult.Success -> state.update { current ->
                    current.copy(members = (current.members + result.data.items).distinctBy { it.id },
                        nextPage = page.advanced(result.data.cursor))
                }
            }
        }
    }

    private fun restoreMember(member: MemberSummaryResponse) {
        val index = state.value.members.indexOfFirst { it.id == member.id }

        if (index < 0) return

        read?.cancel()
        state.update { it.copy(members = it.members - member, nextPage = NextPage(it.nextPage.cursor)) }

        val previous = changes
        changes = viewModelScope.launch {
            previous?.join()

            val command = if (muted) MemberCommand.Unmute else MemberCommand.Unblock
            val result = relationships.change(member.id, command)

            if (result is ApiResult.Error) restore(member, index, result)

            // Removing a row shifts the offset of every page after it.
            if (state.value.loading || state.value.nextPage.cursor != null) load()
        }
    }

    private fun restore(member: MemberSummaryResponse, index: Int, error: ApiResult.Error) {
        val notice = MemberFeedback(error)

        state.update { current ->
            val members = current.members.filterNot { it.id == member.id }.toMutableList()
            members.add(index.coerceAtMost(members.size), member)
            current.copy(members = members, notices = current.notices + notice)
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { BlockedMembersViewModel(appContainer().relationshipRepository, createSavedStateHandle()) }
        }
    }
}
