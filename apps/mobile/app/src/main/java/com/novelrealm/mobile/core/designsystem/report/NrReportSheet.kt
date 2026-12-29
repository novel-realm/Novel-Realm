package com.novelrealm.mobile.core.designsystem.report

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgress
import com.novelrealm.mobile.core.designsystem.row.NrListRow
import com.novelrealm.mobile.core.designsystem.row.NrRowSpec
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.sheetmotion.rememberSheetExit
import com.novelrealm.mobile.core.designsystem.spacing.NrSize

internal enum class NrReportReason { SPOILER, HARASSMENT, INAPPROPRIATE, SPAM, OTHER, IMPERSONATION }

internal enum class NrReportSubject { Content, Member, Private }

internal fun NrReportSubject.reasons() = buildList {
    if (this@reasons == NrReportSubject.Content) add(NrReportReason.SPOILER)

    if (this@reasons == NrReportSubject.Member) add(NrReportReason.IMPERSONATION)
    add(NrReportReason.HARASSMENT)
    add(NrReportReason.INAPPROPRIATE)
    add(NrReportReason.SPAM)
    add(NrReportReason.OTHER)
}

@StringRes
private fun NrReportReason.label() = when (this) {
    NrReportReason.SPOILER -> R.string.feed_report_spoiler_reason
    NrReportReason.IMPERSONATION -> R.string.report_impersonation_reason
    NrReportReason.HARASSMENT -> R.string.feed_report_harassment_reason
    NrReportReason.INAPPROPRIATE -> R.string.feed_report_inappropriate_reason
    NrReportReason.SPAM -> R.string.feed_report_spam_reason
    NrReportReason.OTHER -> R.string.feed_report_other_reason
}

@Composable
internal fun NrReportSheet(onDismiss: () -> Unit, @StringRes title: Int = R.string.feed_report_post_title,
    report: (NrReportReason) -> Unit) {
    val exit = rememberSheetExit(onDismiss)

    NrSheet(NrSheetSpec(stringResource(title)), exit) {
        NrReportOptions(NrReportSubject.Content, null) { reason -> exit.leave { report(reason) } }
    }
}

@Composable
internal fun NrReportOptions(subject: NrReportSubject, sending: String?, report: (NrReportReason) -> Unit) {
    subject.reasons().forEach { reason ->
        val label = stringResource(reason.label())

        NrListRow(NrRowSpec(label, onClick = { report(reason) }, enabled = sending == null),
            trailing = { if (sending == reason.name) NrProgress(Modifier.size(NrSize.iconCompact)) })
    }
}
