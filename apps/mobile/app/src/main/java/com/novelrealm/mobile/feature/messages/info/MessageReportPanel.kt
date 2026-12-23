package com.novelrealm.mobile.feature.messages.info

import com.novelrealm.client.model.ReportReason
import com.novelrealm.mobile.core.designsystem.report.NrReportOptions
import com.novelrealm.mobile.core.designsystem.report.NrReportSubject
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.core.designsystem.button.NrPillButton
import com.novelrealm.mobile.core.designsystem.button.NrPillSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillStyle
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.report.toApiReason
import com.novelrealm.mobile.feature.messages.chrome.wording

/**
 * A report on its way: of the conversation when [messageId] is null; [sending] is the reason being sent, [failure] why
 * the last one was not.
 */
internal data class ReportStep(val messageId: Long? = null, val sending: ReportReason? = null,
    val sent: Boolean = false, val failure: UiText? = null) {
    fun answered(result: ApiResult<Unit>): ReportStep = copy(sending = null, sent = result is ApiResult.Success,
        failure = (result as? ApiResult.Error)?.reportFailure())
}

/** Another try cannot help while an earlier report waits for its review, so that answer keeps its own words. */
private fun ApiResult.Error.reportFailure(): UiText = if (reason == "ALREADY_REPORTED") wording()
    else UiText.Resource(com.novelrealm.mobile.R.string.messages_report_failed_message)

internal data class ReportEvents(val onReason: (ReportReason) -> Unit, val onBlock: () -> Unit, val onClose: () -> Unit,
    val canBlock: Boolean = true)

/** The report as a sheet of its own, from a message or from a request of the list. */
@Composable
internal fun MessageReportPanel(step: ReportStep, peer: String, events: ReportEvents) {
    NrSheet(NrSheetSpec(stringResource(com.novelrealm.mobile.R.string.messages_report_title)), events.onClose) {
        ReportContent(step, peer, events)
    }
}

/** The reasons, sent at the first tap, then the thanks with the way to block. */
@Composable
internal fun ReportContent(step: ReportStep, peer: String, events: ReportEvents) {
    if (step.sent) {
        ReportThanks(peer, events)

        return
    }

    Column(Modifier.fillMaxWidth()) {
        val question = stringResource(
            if (step.messageId == null) com.novelrealm.mobile.R.string.messages_report_conversation_question
            else com.novelrealm.mobile.R.string.messages_report_message_question)
        SheetLine(question)

        NrReportOptions(NrReportSubject.Private, step.sending?.name) { events.onReason(it.toApiReason()) }

        step.failure?.let { SheetLine(it.resolve(), error = true) }
    }
}

@Composable
private fun ReportThanks(peer: String, events: ReportEvents) {
    Column(Modifier.fillMaxWidth().padding(horizontal = NrSpace.lg, vertical = NrSpace.md),
        verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        NrIcon(NrIconSpec(Icons.Outlined.CheckCircle, null), Modifier.size(NrSize.iconState),
            tint = MaterialTheme.colorScheme.primary)
        NrText(NrTextRole.Section, stringResource(com.novelrealm.mobile.R.string.messages_report_thanks_title),
            options = NrTextOptions(color = MaterialTheme.colorScheme.onSurface))
        NrText(NrTextRole.Secondary, stringResource(com.novelrealm.mobile.R.string.messages_report_thanks_message),
            options = NrTextOptions(color = MaterialTheme.colorScheme.onSurfaceVariant))
        PillRow {
            if (events.canBlock) NrPillButton(NrPillSpec(
                stringResource(com.novelrealm.mobile.R.string.messages_block_confirm_title, peer),
                NrPillStyle.Outlined), events.onBlock)
            NrPillButton(NrPillSpec(stringResource(com.novelrealm.mobile.R.string.common_close)), events.onClose)
        }
    }
}

@Composable
internal fun SheetLine(text: String, error: Boolean = false) {
    NrText(NrTextRole.Secondary, text,
        Modifier.fillMaxWidth().padding(horizontal = NrSpace.lg, vertical = NrSpace.md), NrTextOptions(
            color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant))
}

/** Pills at the end of a sheet, 8 dp apart. */
@Composable
internal fun PillRow(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = NrSpace.sm), Arrangement.spacedBy(NrSpace.sm, Alignment.End)) {
        content()
    }
}
