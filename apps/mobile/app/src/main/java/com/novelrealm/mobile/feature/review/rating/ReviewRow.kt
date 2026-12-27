package com.novelrealm.mobile.feature.review.rating

import androidx.compose.runtime.saveable.rememberSaveable
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import androidx.compose.material.icons.Icons
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.veil.NrVeilUiState
import com.novelrealm.mobile.core.ui.report.reporting
import com.novelrealm.mobile.core.ui.report.ReportTarget
import com.novelrealm.client.model.Target as ReportKind
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.novelrealm.client.model.ReviewResponse
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.core.ui.avatar.profileLink
import com.novelrealm.mobile.core.ui.date.dateLabel
import com.novelrealm.mobile.core.ui.date.rememberDateFormatter
import com.novelrealm.mobile.core.ui.discussion.SpoilerGuard

@Composable
internal fun ReviewRow(review: ReviewResponse, mine: Boolean, onOpenMember: (Long) -> Unit,
    modifier: Modifier = Modifier) {
    val author = AvatarIdentity.of(review.userId, review.pseudo, review.avatarUrl, review.authorDeleted)
    val profile = Modifier.profileLink(author) { author.userId?.let(onOpenMember) }

    Column(modifier.fillMaxWidth().padding(horizontal = NrSpace.lg, vertical = NrSpace.md),
        verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.md), verticalAlignment = Alignment.CenterVertically) {
            UserAvatar(author, NrSize.iconState, Modifier.clip(NrShape.circle).then(profile))
            Column(Modifier.weight(1f)) {
                NrText(NrTextRole.Item, author.displayName(), Modifier.clip(NrShape.small).then(profile))
                CompositionLocalProvider(LocalContentColor provides materialColors().inkMuted) {
                    NrText(NrTextRole.Meta, dateLabel(review.createdAt, formatter = rememberDateFormatter()))
                }
            }

            RatingBar(review.rating)
            ReviewReportButton(review)
        }

        ReviewBody(review, mine)
    }
}

@Composable
private fun ReviewReportButton(review: ReviewResponse) {
    val reports = reporting()
    val author = review.userId

    if (reports.viewer == null || reports.viewer == author || review.authorDeleted) return

    NrIconButton(NrIconButtonSpec(stringResource(R.string.common_report), Icons.Outlined.Flag), {
        reports.open(ReportTarget(ReportKind.REVIEW, review.id, author, review.pseudo))
    })
}

@Composable
private fun ReviewBody(review: ReviewResponse, mine: Boolean) {
    val body = review.body?.takeIf { it.isNotBlank() } ?: return

    key(review.id, review.updatedAt, review.spoiler) {
        var revealed by rememberSaveable { mutableStateOf(false) }
        val state = NrVeilUiState(spoiler = review.spoiler, mine = mine, revealed = revealed)

        SpoilerGuard(state.reason, { revealed = true }) { NrText(NrTextRole.Body, body) }
    }
}
