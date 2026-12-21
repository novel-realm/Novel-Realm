package com.novelrealm.mobile.feature.profile.report

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal const val MAX_REPORT_REASON = 1000

data class ReportMemberUiState(val reason: String = "", val busy: Boolean = false, val sent: Boolean = false,
    val finished: Boolean = false, val error: UiText? = null)

sealed interface ReportMemberAction {
    data class Edit(val reason: String) : ReportMemberAction
    data object Send : ReportMemberAction
    data object Mute : ReportMemberAction
    data object Block : ReportMemberAction
    data object Done : ReportMemberAction
}

class ReportMemberViewModel(private val memberId: Long, private val handle: SavedStateHandle,
    private val relationships: RelationshipRepository) : ViewModel() {
    private val state = MutableStateFlow(ReportMemberUiState(reason = handle["reason"] ?: "",
        sent = handle.get<Boolean>("sent") == true))
    val uiState: StateFlow<ReportMemberUiState> = state.asStateFlow()

    fun onAction(action: ReportMemberAction) {
        if (state.value.busy) return

        when (action) {
            is ReportMemberAction.Edit -> if (!state.value.sent && action.reason.length <= MAX_REPORT_REASON) {
                handle["reason"] = action.reason
                state.update { it.copy(reason = action.reason, error = null) }
            }
            ReportMemberAction.Send -> send()
            ReportMemberAction.Mute -> restrict(MemberCommand.Mute)
            ReportMemberAction.Block -> restrict(MemberCommand.Block)
            ReportMemberAction.Done -> {
                handle.remove<Boolean>("sent")
                state.value = ReportMemberUiState()
            }
        }
    }

    private fun send() {
        val reason = state.value.reason

        if (reason.isBlank() || state.value.sent) return

        state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val result = relationships.report(memberId, reason)) {
                is ApiResult.Success -> {
                    handle.remove<String>("reason")
                    handle["sent"] = true
                    state.value = ReportMemberUiState(sent = true)
                }
                is ApiResult.Error -> state.update { it.copy(busy = false, error = result.toUiText()) }
            }
        }
    }

    private fun restrict(command: MemberCommand) {
        if (!state.value.sent || state.value.finished) return

        state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val result = relationships.change(memberId, command)) {
                is ApiResult.Success -> state.update { it.copy(busy = false, finished = true) }
                is ApiResult.Error -> state.update { it.copy(busy = false, error = result.toUiText()) }
            }
        }
    }

    companion object {
        fun factory(memberId: Long) = viewModelFactory {
            initializer {
                ReportMemberViewModel(memberId, createSavedStateHandle(), appContainer().relationshipRepository)
            }
        }
    }
}
