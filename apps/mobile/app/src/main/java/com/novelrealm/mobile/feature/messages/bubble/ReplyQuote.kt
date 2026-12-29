package com.novelrealm.mobile.feature.messages.bubble

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.novelrealm.client.model.ReplyResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.excerpt.onRunningLines
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.feature.messages.preview.avatar

/** The share of the timeline's width a quote takes at most, narrower than the bubble that answers it. */
private const val QUOTE_WIDTH = 0.7f

/** How far the answering bubble covers the foot of its quote, so that the two read as one. */
private val Tuck = NrSocialGeometry.replyInset

@Composable
@ReadOnlyComposable
internal fun ReplyResponse.previewWords(): String = when {
    removed -> stringResource(R.string.messages_bubble_quote_removed_message)
    spoilerHidden -> stringResource(R.string.ui_preview_spoiler_hidden)
    else -> excerpt?.onRunningLines() ?: stringResource(R.string.messages_bubble_quote_default_message)
}

/**
 * The message a reply answers, out of its bubble as Instagram draws it: a muted line saying who answers whom, over a
 * faded bubble of the quoted text on the replier's side, its foot tucked under the reply. A quote of your own message
 * keeps a hint of your colour. A tap scrolls to the original, which flashes.
 */
@Composable
internal fun ReplyContext(reply: ReplyResponse, item: BubbleItem, onJump: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val label = replyLabel(item.mine, reply.senderId != item.peer.id, item.peer.avatar().displayName()).resolve()
    val excerpt = reply.previewWords()
    val description = stringResource(R.string.messages_bubble_quote_accessibility_description, label, excerpt)

    Column(Modifier.padding(top = NrSpace.sm).clickable(
        onClickLabel = stringResource(R.string.messages_bubble_quote_open_description), onClick = onJump)
        .clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = if (item.mine) Alignment.End else Alignment.Start) {
        Row(Modifier.padding(horizontal = NrSpace.xs).padding(bottom = NrSpace.xs),
            horizontalArrangement = Arrangement.spacedBy(NrSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            NrIcon(NrIconSpec(Icons.AutoMirrored.Outlined.Reply, null),
                Modifier.size(NrSize.iconMeta - NrSpace.hair), tint = colors.onSurfaceVariant)
            NrText(NrTextRole.Caption, label, options = NrTextOptions(color = colors.onSurfaceVariant, maxLines = 1,
                    overflow = TextOverflow.Ellipsis))
        }

        QuoteBubble(excerpt, reply.removed, own = reply.senderId != item.peer.id)
    }
}

@Composable
private fun QuoteBubble(excerpt: String, removed: Boolean, own: Boolean) {
    val colors = MaterialTheme.colorScheme
    val accent = colors.primary
    val fill = if (own) accent.copy(alpha = OWN_FILL).compositeOver(colors.surface) else colors.surface
    val ring = if (own) accent.copy(alpha = OWN_RING).compositeOver(colors.surface) else colors.outlineVariant
    val ink = if (own) accent.copy(alpha = OWN_INK).compositeOver(colors.onSurfaceVariant) else colors.onSurfaceVariant

    NrText(NrTextRole.Secondary, excerpt,
        Modifier.tucked(Tuck).clip(NrShape.large).background(fill).border(NrLayout.hairline, ring,
        NrShape.large).padding(start = NrSpace.md + NrSpace.hair, end = NrSpace.md + NrSpace.hair, top = NrSpace.sm,
        bottom = NrSpace.sm + Tuck), NrTextOptions(color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
            fontStyle = if (removed) FontStyle.Italic else null))
}

/** How much of the accent tints the fill, the ring and the ink of a quote of your own message. */
private const val OWN_FILL = 0.16f
private const val OWN_RING = 0.28f
private const val OWN_INK = 0.5f

/** At most [QUOTE_WIDTH] of the room, and [tuck] shorter than drawn, so that what follows covers its foot. */
private fun Modifier.tucked(tuck: Dp): Modifier = layout { measurable, constraints ->
    val narrow = constraints.copy(maxWidth = (constraints.maxWidth * QUOTE_WIDTH).toInt())
    val placeable = measurable.measure(narrow)
    val shown = (placeable.height - tuck.roundToPx()).coerceAtLeast(0)

    layout(placeable.width, shown) { placeable.place(0, 0) }
}

/** Who answers whom: « Vous avez répondu à Léa », « Léa vous a répondu », or a reply to one's own message. */
internal fun replyLabel(mine: Boolean, quotesMine: Boolean, peer: String): UiText = when {
    mine && quotesMine -> UiText.Resource(R.string.messages_bubble_reply_to_own_message)
    mine -> UiText.Resource(R.string.messages_bubble_reply_to_peer, listOf(peer))
    quotesMine -> UiText.Resource(R.string.messages_bubble_reply_from_peer, listOf(peer))
    else -> UiText.Resource(R.string.messages_bubble_reply_peer_to_own, listOf(peer))
}
