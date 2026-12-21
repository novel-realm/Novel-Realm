package com.novelrealm.mobile.app.community

import kotlinx.coroutines.flow.combine
import com.novelrealm.client.model.ReportReason
import com.novelrealm.mobile.core.ui.report.ReportTarget
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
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

internal data class ReportUiState(val target: ReportTarget? = null, val reason: String = "", val busy: Boolean = false,
    val sent: Boolean = false, val finished: Boolean = false, val error: UiText? = null)

internal sealed interface ReportAction {
    data class Open(val target: ReportTarget) : ReportAction
    data class Send(val reason: ReportReason) : ReportAction
    data object Mute : ReportAction
    data object Block : ReportAction
    data object Done : ReportAction
}

internal class ReportViewModel(private val handle: SavedStateHandle, private val relationships: RelationshipRepository,
    private val publications: SocialPublicationRepository? = null) : ViewModel() {
    private val state = MutableStateFlow(ReportUiState(handle.get<String>("target")?.let(ReportTarget::decode),
        reason = handle["reason"] ?: "", sent = handle.get<Boolean>("sent") == true))
    val uiState: StateFlow<ReportUiState> = state.asStateFlow()

    internal suspend fun watchReceipts() {
        val receipts = publications?.reportReceipts ?: return

        combine(receipts.entries, uiState) { queue, current ->
            queue.firstOrNull()?.takeIf { current.target == null }
        }.collect { receipt ->
            if (receipt != null && state.value.target == null && receipts.take(receipt)) {
                open(ReportTarget(receipt.kind, receipt.id, receipt.author, receipt.name), sent = true)
            }
        }
    }

    private fun open(target: ReportTarget, sent: Boolean = false) {
        if (state.value.target != null) return

        handle["target"] = target.encode()
        handle["sent"] = sent
        handle.remove<String>("reason")
        state.value = ReportUiState(target, sent = sent)
    }

    fun onAction(action: ReportAction) {
        if (state.value.busy) return

        when (action) {
            is ReportAction.Open -> open(action.target)
            is ReportAction.Send -> send(action.reason)
            ReportAction.Mute -> restrict(MemberCommand.Mute)
            ReportAction.Block -> restrict(MemberCommand.Block)
            ReportAction.Done -> {
                handle.remove<Boolean>("sent")
                handle.remove<String>("target")
                handle.remove<String>("reason")
                state.value = ReportUiState()
            }
        }
    }

    private fun send(reason: ReportReason) {
        val target = state.value.target ?: return

        if (state.value.sent) return

        handle["reason"] = reason.name
        state.update { it.copy(busy = true, reason = reason.name, error = null) }
        viewModelScope.launch {
            when (val result = relationships.report(target.id, reason, target.kind)) {
                is ApiResult.Success -> {
                    handle.remove<String>("reason")
                    handle["sent"] = true
                    state.value = ReportUiState(target, sent = true)
                }
                is ApiResult.Error -> state.update { it.copy(busy = false, error = result.toUiText()) }
            }
        }
    }

    private fun restrict(command: MemberCommand) {
        val memberId = state.value.target?.author ?: return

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
        val Factory = viewModelFactory {
            initializer {
                ReportViewModel(createSavedStateHandle(), appContainer().relationshipRepository,
                    appContainer().socialPublicationRepository)
            }
        }
    }
}
