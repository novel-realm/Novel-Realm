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
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.noticequeue.MemberFeedback
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

    fun onAction(action: BlockedMembersAction) {
        when (action) {
            BlockedMembersAction.More -> state.value.cursor?.takeUnless { state.value.loading }?.let(::load)
            BlockedMembersAction.Load -> load(null)
            is BlockedMembersAction.Restore -> restoreMember(action.member)
            is BlockedMembersAction.NoticeHandled -> state.update { current ->
                current.copy(notices = current.notices.filterNot { it.id == action.id })
            }
        }
    }

    private fun load(cursor: String?) {
        read?.cancel()
        state.update { it.copy(loading = true, error = null, cursor = cursor) }

        val pending = changes
        read = viewModelScope.launch {
            pending?.join()

            val result = relationships.restricted(cursor, muted)

            when (result) {
                is ApiResult.Error -> state.update { it.copy(loading = false, error = result) }
                is ApiResult.Success -> state.update { current ->
                    val kept = if (cursor == null) emptyList() else current.members
                    current.copy(members = (kept + result.data.items).distinctBy { it.id },
                        cursor = result.data.nextCursor, loading = false)
                }
            }
        }
    }

    private fun restoreMember(member: MemberSummaryResponse) {
        val index = state.value.members.indexOfFirst { it.id == member.id }

        if (index < 0) return

        read?.cancel()
        state.update { it.copy(members = it.members - member) }

        val previous = changes
        changes = viewModelScope.launch {
            previous?.join()

            val command = if (muted) MemberCommand.Unmute else MemberCommand.Unblock
            val result = relationships.change(member.id, command)

            if (result is ApiResult.Error) restore(member, index, result)

            // Removing a row shifts the offset of every page after it.
            if (state.value.loading || state.value.cursor != null) load(null)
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
