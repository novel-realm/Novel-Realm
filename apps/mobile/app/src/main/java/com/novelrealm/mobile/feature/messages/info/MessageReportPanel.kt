package com.novelrealm.mobile.feature.messages.info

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
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgress
import com.novelrealm.mobile.core.designsystem.row.NrListRow
import com.novelrealm.mobile.core.designsystem.row.NrRowSpec
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

/** A report on its way: of the conversation when [messageId] is null; [sending] is the reason being sent. */
internal data class ReportStep(val messageId: Long? = null, val sending: String? = null, val sent: Boolean = false,
    val failed: Boolean = false)

internal data class ReportEvents(val onReason: (String) -> Unit, val onBlock: () -> Unit, val onClose: () -> Unit,
    val canBlock: Boolean = true)

/** The report as a sheet of its own, from a message or from a request of the list. */
@Composable
internal fun ReportSheet(step: ReportStep, peer: String, events: ReportEvents) {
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

        val reasons = listOf(stringResource(com.novelrealm.mobile.R.string.messages_report_harassment),
            stringResource(com.novelrealm.mobile.R.string.messages_report_inappropriate),
            stringResource(com.novelrealm.mobile.R.string.messages_report_spam),
            stringResource(com.novelrealm.mobile.R.string.messages_report_other))

        reasons.forEach { reason ->
            NrListRow(NrRowSpec(reason, onClick = { events.onReason(reason) }, enabled = step.sending == null),
                trailing = { if (step.sending == reason) NrProgress(Modifier.size(NrSize.iconCompact)) })
        }

        if (step.failed) {
            SheetLine(stringResource(com.novelrealm.mobile.R.string.messages_report_failed_message), error = true)
        }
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
