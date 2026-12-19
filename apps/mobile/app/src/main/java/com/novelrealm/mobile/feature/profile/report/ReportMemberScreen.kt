package com.novelrealm.mobile.feature.profile.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.novelrealm.mobile.core.designsystem.field.NrFieldEvents
import com.novelrealm.mobile.core.designsystem.field.NrFieldKind
import com.novelrealm.mobile.core.designsystem.field.NrFieldModel
import com.novelrealm.mobile.core.designsystem.field.NrTextField
import com.novelrealm.mobile.core.designsystem.field.rememberDraftFieldState
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.navigation.MoveWhenResumed

@Composable
fun ReportMemberScreen(route: ReportMemberRoute, navigation: ReportMemberNavigation, modifier: Modifier = Modifier,
    viewModel: ReportMemberViewModel = viewModel(key = "report-${route.userId}",
        factory = ReportMemberViewModel.factory(route.userId))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val send = viewModel::onAction
    val close = {
        if (state.sent) send(ReportMemberAction.Done)
        navigation.onBack()
    }

    MoveWhenResumed(state.finished) { close() }

    val title = if (state.sent) stringResource(R.string.profile_report_success_title)
        else stringResource(R.string.profile_report_title, route.pseudo)

    NrSheet(NrSheetSpec(title, allowPartial = false, dismissible = !state.busy), close, modifier) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(NrSpace.lg),
            verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
            if (state.sent) SafetyOptions(state, route.pseudo, send, close) else ReportForm(state, send)
        }
    }
}

@Composable
private fun ReportForm(state: ReportMemberUiState, send: (ReportMemberAction) -> Unit) {
    val field = rememberDraftFieldState(state.reason)
    val status = when {
        state.busy -> NrButtonStatus.Loading
        state.reason.isBlank() -> NrButtonStatus.Disabled
        else -> NrButtonStatus.Ready
    }

    NrTextField(NrFieldModel(field.value, stringResource(R.string.profile_report_reason_label),
        NrFieldKind.Multiline, enabled = !state.busy, error = state.error?.resolve()),
        NrFieldEvents({ value ->
            if (value.text.length <= MAX_REPORT_REASON) {
                field.edit(value)?.let { send(ReportMemberAction.Edit(it)) }
            }
        }))
    NrButton(NrButtonSpec(stringResource(R.string.profile_report_submit_label), state = status),
        { send(ReportMemberAction.Send) }, Modifier.fillMaxWidth())
}

@Composable
private fun SafetyOptions(state: ReportMemberUiState, pseudo: String, send: (ReportMemberAction) -> Unit,
    close: () -> Unit) {
    var blocking by rememberSaveable { mutableStateOf(false) }
    val status = if (state.busy) NrButtonStatus.Disabled else NrButtonStatus.Ready

    Column(verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        if (blocking) {
            NrText(NrTextRole.Section, stringResource(R.string.profile_block_confirm, pseudo))
            NrText(NrTextRole.Secondary, stringResource(R.string.profile_block_help))
            NrButton(NrButtonSpec(stringResource(R.string.common_block), NrButtonKind.Destructive, status),
                { send(ReportMemberAction.Block) }, Modifier.fillMaxWidth())
            NrButton(NrButtonSpec(stringResource(R.string.common_cancel), NrButtonKind.Text, status),
                { blocking = false }, Modifier.fillMaxWidth())
        } else {
            NrText(NrTextRole.Secondary, stringResource(R.string.profile_report_success_message))
            NrButton(NrButtonSpec(stringResource(R.string.common_mute), NrButtonKind.Secondary, status),
                { send(ReportMemberAction.Mute) }, Modifier.fillMaxWidth())
            NrButton(NrButtonSpec(stringResource(R.string.common_block), NrButtonKind.DestructiveText, status),
                { blocking = true }, Modifier.fillMaxWidth())
            NrButton(NrButtonSpec(stringResource(R.string.profile_report_done_label), state = status),
                close, Modifier.fillMaxWidth())
        }

        state.error?.let { NrText(NrTextRole.Secondary, it.resolve()) }
    }
}
