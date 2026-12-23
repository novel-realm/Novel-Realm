package com.novelrealm.mobile.feature.socialfeed.states

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import coil3.compose.AsyncImage
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.outbox.OutboxPhase
import com.novelrealm.mobile.core.data.outbox.OutboxPost
import com.novelrealm.mobile.core.data.outbox.PostFailure
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgress
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.link.unlinkedNovelText
import java.io.File

/**
 * A post of the member on its way, on top of the tab: its first image and a bar that fills as the images leave; a line
 * while it waits for the posts before it; then « Réessayer » and « Abandonner » when it failed, and a tap that opens it
 * again in the composer, unless it shares a review, which is written elsewhere.
 */
@Composable
fun OutboxRow(post: OutboxPost, commands: OutboxCommands, modifier: Modifier = Modifier) {
    when (val phase = post.phase) {
        OutboxPhase.Queued -> OutboxLine(
            post.draft, stringResource(com.novelrealm.mobile.R.string.feed_outbox_queued_state), modifier,
        )
        is OutboxPhase.Sending -> Column(modifier.fillMaxWidth()) {
            val progress = phase.progress

            if (progress == null) NrProgress(null, Modifier.fillMaxWidth())
            else NrProgress({ progress }, Modifier.fillMaxWidth())

            val label = progress?.let {
                stringResource(com.novelrealm.mobile.R.string.feed_outbox_sending_state, (it * PERCENT).toInt())
            }

            OutboxLine(post.draft, label ?: stringResource(com.novelrealm.mobile.R.string.feed_outbox_sending_message))
        }
        is OutboxPhase.Failed -> Row(modifier.clickable(enabled = post.draft.reviewId == null,
            onClickLabel = stringResource(com.novelrealm.mobile.R.string.feed_edit_post_description),
            onClick = { commands.edit(post.key) }), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                OutboxLine(post.draft, post.failureLabel(phase.reason))
            }

            if (post.canRetry) {
                NrIconButton(NrIconButtonSpec(
                    stringResource(com.novelrealm.mobile.R.string.common_retry), Icons.Outlined.Refresh,
                ), { commands.retry(post.key) })
            }

            NrIconButton(NrIconButtonSpec(
                stringResource(com.novelrealm.mobile.R.string.feed_abandon_post_description), Icons.Outlined.Close,
            ), { commands.abandon(post.key) })
        }
    }
}

/**
 * What the row of a post on its way leads to, each given the key of that post: sending it again, giving it up, or
 * opening it in the composer.
 */
data class OutboxCommands(val retry: (String) -> Unit, val abandon: (String) -> Unit, val edit: (String) -> Unit)

@Composable
private fun OutboxLine(draft: PostDraft, label: String, modifier: Modifier = Modifier) {
    val image = draft.images.firstOrNull()

    Row(modifier.padding(horizontal = NrSpace.lg, vertical = NrSpace.md),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        if (image != null) {
            AsyncImage(File(image.path), null, Modifier.size(NrSize.iconState).clip(NrShape.small),
                contentScale = ContentScale.Crop)
        } else {
            NrIcon(NrIconSpec(Icons.AutoMirrored.Outlined.Send, null), Modifier.size(NrSize.iconMeta),
                tint = materialAppearance().colors.inkMuted)
        }

        NrText(NrTextRole.Secondary, label)
    }
}

private const val PERCENT = 100

@Composable
private fun OutboxPost.failureLabel(reason: PostFailure): String = when {
    reviewQuote -> stringResource(R.string.feed_outbox_quote_review_message)
    draft.removedSincePublished -> stringResource(R.string.feed_outbox_removed_message)
    draft.earlierVersionPublished -> stringResource(R.string.feed_outbox_earlier_version_message)
    else -> stringResource(R.string.ui_post_send_failure_message, reason.label().resolve())
}

private fun PostFailure.label(): UiText = when (this) {
    PostFailure.Interrupted -> UiText.Resource(R.string.ui_post_interrupted_message)
    is PostFailure.Unlinked -> unlinkedNovelText(standing.refused)
    is PostFailure.Request -> error.toUiText()
}
