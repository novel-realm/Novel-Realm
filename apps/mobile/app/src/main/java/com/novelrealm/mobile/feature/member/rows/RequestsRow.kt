package com.novelrealm.mobile.feature.member.rows

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.client.model.FollowRequestSummaryResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarSize
import com.novelrealm.mobile.core.designsystem.badge.NrBadge
import com.novelrealm.mobile.core.designsystem.badge.NrBadgeSpec
import com.novelrealm.mobile.core.designsystem.count.namesAndOthers
import com.novelrealm.mobile.core.designsystem.gesture.NrPressActions
import com.novelrealm.mobile.core.designsystem.gesture.nrPress
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve

/** Names the requesters when requests arrived, otherwise returns the number of requests sent. */
internal fun requestsLine(summary: FollowRequestSummaryResponse): UiText {
    if (summary.received == 0L) {
        return UiText.Plural(R.plurals.member_sent_requests_count, summary.sent.toInt())
    }

    return namesAndOthers(summary.faces.map { UiText.Raw(it.pseudo) }, summary.received.toInt())
}

/** The first row of the owner's Followers tab while requests wait, received or sent: it opens them. */
@Composable
internal fun RequestsRow(summary: FollowRequestSummaryResponse, open: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Row(modifier.fillMaxWidth().nrPress(NrPressActions(
        stringResource(R.string.member_view_requests_description), open, "", null))
        .padding(horizontal = NrSpace.lg, vertical = NrSpace.md),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.md),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(NrAvatarSize.list).background(colors.surfaceContainerHigh, NrShape.circle),
            contentAlignment = Alignment.Center) {
            NrIcon(NrIconSpec(Icons.Outlined.PersonAddAlt, null), Modifier.size(NrSize.iconAction),
                tint = colors.onSurfaceVariant)
        }

        Column(Modifier.weight(1f)) {
            NrText(NrTextRole.Item, stringResource(R.string.member_requests_title),
                options = NrTextOptions(fontWeight = FontWeight.SemiBold, color = colors.onSurface, maxLines = 1,
                    overflow = TextOverflow.Ellipsis))
            NrText(NrTextRole.Secondary, requestsLine(summary).resolve(),
                options = NrTextOptions(color = colors.onSurfaceVariant, maxLines = 1,
                    overflow = TextOverflow.Ellipsis))
        }

        if (summary.received > 0) {
            val description = pluralStringResource(R.plurals.member_pending_requests_count,
                summary.received.toInt(), summary.received.toInt())
            NrBadge(NrBadgeSpec.Count(summary.received, description = description))
        }

        NrIcon(NrIconSpec(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null), Modifier.size(NrSize.iconInline),
            tint = colors.onSurfaceVariant)
    }
}
