package com.novelrealm.mobile.app.community

import androidx.compose.runtime.SideEffect
import com.novelrealm.mobile.core.ui.block.BlockMemberDialog
import com.novelrealm.mobile.core.ui.report.toApiReason
import com.novelrealm.mobile.core.ui.report.reporting
import com.novelrealm.mobile.core.designsystem.report.NrReportOptions
import com.novelrealm.mobile.core.designsystem.report.NrReportSubject
import com.novelrealm.client.model.Target as ReportKind
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve

@Composable
internal fun ReportPanel(viewer: Long?,
    model: ReportViewModel = viewModel(key = "reports-$viewer", factory = ReportViewModel.Factory)) {
    val state by model.uiState.collectAsStateWithLifecycle()
    val reports = reporting()

    LaunchedEffect(model) { model.watchReceipts() }
    LaunchedEffect(model, reports) {
        reports.requests.collect { model.onAction(ReportAction.Open(it)) }
    }

    val target = state.target ?: return
    val close = { model.onAction(ReportAction.Done) }
    val member = target.kind == ReportKind.MEMBER
    val title = when {
        state.sent -> stringResource(R.string.profile_report_success_title)
        member -> stringResource(R.string.profile_report_title, target.name)
        else -> stringResource(R.string.common_report)
    }

    if (state.finished) SideEffect { close() }
    NrSheet(NrSheetSpec(title, allowPartial = false, dismissible = !state.busy), close) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(NrSpace.lg)) {
            if (state.sent) {
                SafetyOptions(state, model::onAction, close)
            } else {
                val subject = if (member) NrReportSubject.Member else NrReportSubject.Content
                NrReportOptions(subject, state.reason.takeIf { state.busy }) {
                    model.onAction(ReportAction.Send(it.toApiReason()))
                }

                state.error?.let { NrText(NrTextRole.Secondary, it.resolve()) }
            }
        }
    }
}

@Composable
private fun SafetyOptions(state: ReportUiState, send: (ReportAction) -> Unit, close: () -> Unit) {
    val status = if (state.busy) NrButtonStatus.Disabled else NrButtonStatus.Ready

    state.blocking?.let { prompt ->
        BlockMemberDialog(prompt, { send(ReportAction.Block) }, { send(ReportAction.AskBlock(open = false)) })
    }

    Column(verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        if (state.target?.restrictable == true) {
            RestrictionOptions(status, { send(ReportAction.Mute) }, { send(ReportAction.AskBlock(open = true)) })
        } else NrText(NrTextRole.Secondary, stringResource(R.string.messages_report_thanks_message))

        NrButton(NrButtonSpec(stringResource(R.string.profile_report_done_label), state = status),
            close, Modifier.fillMaxWidth())
        state.error?.let { NrText(NrTextRole.Secondary, it.resolve()) }
    }
}

/** What a reader may still do about a member they reported. */
@Composable
private fun ColumnScope.RestrictionOptions(status: NrButtonStatus, onMute: () -> Unit, onBlock: () -> Unit) {
    NrText(NrTextRole.Secondary, stringResource(R.string.profile_report_success_message))
    NrButton(NrButtonSpec(stringResource(R.string.common_mute), NrButtonKind.Secondary, status), onMute,
        Modifier.fillMaxWidth())
    NrButton(NrButtonSpec(stringResource(R.string.common_block), NrButtonKind.DestructiveText, status), onBlock,
        Modifier.fillMaxWidth())
}
