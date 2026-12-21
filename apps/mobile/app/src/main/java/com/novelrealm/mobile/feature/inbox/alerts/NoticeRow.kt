package com.novelrealm.mobile.feature.inbox.alerts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.RemoveDone
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.ui.notification.NoticeHeadline
import com.novelrealm.mobile.core.designsystem.button.NrPillButton
import com.novelrealm.mobile.core.designsystem.button.NrPillSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillStyle
import com.novelrealm.mobile.core.designsystem.gesture.NrSwipeCommand
import com.novelrealm.mobile.core.designsystem.gesture.NrSwipeRow
import com.novelrealm.mobile.core.designsystem.gesture.NrSwipeSpec
import com.novelrealm.mobile.core.designsystem.highlight.animateUnreadFill
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.date.relativeTimeLabel
import com.novelrealm.mobile.core.ui.date.rememberDateFormatter
import com.novelrealm.mobile.core.ui.discussion.SpoilerGuard

/**
 * A notification as X and Bluesky lay them: who acted with the kind on the corner of the avatar, the names in bold,
 * the text acted on in one line or the spoiler line in its place, where and when, on a tinted row while it is unread.
 */
@Composable
internal fun NoticeRow(row: NoticeRowSpec, events: NoticeEvents, modifier: Modifier = Modifier) {
    val group = row.group
    val unreadLabel = stringResource(R.string.inbox_notice_mark_unread_label)
    val readLabel = stringResource(R.string.inbox_notice_mark_read_label)
    val unreadState = stringResource(R.string.inbox_notice_unread_state)
    val swipe = if (group.read) NrSwipeCommand(unreadLabel, Icons.Outlined.RemoveDone, events.changeRead)
        else NrSwipeCommand(readLabel, Icons.Outlined.Done, events.changeRead)
    val fill = animateUnreadFill(!group.read)

    NrSwipeRow(NrSwipeSpec(group.lead.id, end = swipe), modifier) {
        Row(Modifier.fillMaxWidth().background(fill)
            .semantics { if (!group.read) stateDescription = unreadState }
            .clickable(role = Role.Button, onClick = events.open)
            .padding(horizontal = NrSpace.lg, vertical = NrSpace.md),
            horizontalArrangement = Arrangement.spacedBy(NrSpace.md)) {
            NoticeLeading(group, events, ring = fill)
            NoticeText(row, events, Modifier.weight(1f))
        }
    }
}

/** A row as the list shows it: its notifications, and whether a request is being answered. */
internal data class NoticeRowSpec(val group: NoticeGroup, val answering: Boolean = false)

@Composable
private fun NoticeText(row: NoticeRowSpec, events: NoticeEvents, modifier: Modifier = Modifier) {
    val lead = row.group.lead
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val time = relativeTimeLabel(lead.createdAt, formatter = rememberDateFormatter()).resolve()
    val meta = lead.metaLine(time)
    val metaParts = mutableListOf<String>()

    for (part in meta) metaParts += part.resolve()

    val metaLine = metaParts.joinToString(" · ")

    Column(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(NrSpace.hair)) {
            NoticeHeadlineText(row.group.headline(), type.bodyMedium, colors.onSurface)
            NoticePreviewLine(lead, events.open)
            NrText(NrTextRole.Meta, metaLine, options = NrTextOptions(color = colors.onSurfaceVariant, maxLines = 1,
                    overflow = TextOverflow.Ellipsis))
        }

        if (lead.kind == KIND_REQUEST) RequestAnswers(row.answering, events.answer)
    }
}

/** The text acted on, or « Spoiler masqué · Afficher » when it is beyond the reader or marked: opening is a choice. */
@Composable
private fun NoticePreviewLine(notice: SocialNoticeResponse, open: () -> Unit) {
    when (val preview = notice.preview()) {
        is NoticePreview.Text -> NrText(NrTextRole.Secondary, preview.text.resolve(),
            options = NrTextOptions(color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                overflow = TextOverflow.Ellipsis))
        NoticePreview.Masked -> SpoilerGuard(open) {}
        NoticePreview.None -> Unit
    }
}

@Composable
private fun RequestAnswers(answering: Boolean, answer: (Boolean) -> Unit) {
    val accept = stringResource(R.string.inbox_notice_accept_label)
    val acceptDescription = stringResource(R.string.inbox_notice_accept_description)
    val decline = stringResource(R.string.inbox_notice_decline_label)
    val declineDescription = stringResource(R.string.inbox_notice_decline_description)

    Row(Modifier.padding(top = NrSpace.xs), horizontalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        NrPillButton(NrPillSpec(accept, busy = answering, clickLabel = acceptDescription), { answer(true) })
        NrPillButton(NrPillSpec(decline, NrPillStyle.Outlined, clickLabel = declineDescription),
            { if (!answering) answer(false) })
    }
}

@Composable
private fun NoticeHeadlineText(headline: NoticeHeadline, style: androidx.compose.ui.text.TextStyle,
    color: androidx.compose.ui.graphics.Color) {
    val text = headline.text.resolve()
    val emphasized = mutableListOf<String>()

    for (part in headline.strong) emphasized += part.resolve()

    val annotated = buildAnnotatedString {
        append(text)

        var fromIndex = 0
        emphasized.forEach { value ->
            val start = text.indexOf(value, fromIndex)

            if (start >= 0) {
                addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), start, start + value.length)
                fromIndex = start + value.length
            }
        }
    }

    NrText(NrTextRole.Inherit, annotated,
        options = NrTextOptions(style = style, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis))
}
