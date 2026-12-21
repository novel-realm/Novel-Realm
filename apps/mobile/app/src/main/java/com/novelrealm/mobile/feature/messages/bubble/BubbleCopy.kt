package com.novelrealm.mobile.feature.messages.bubble

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.OutlinedFlag
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.gesture.NrSwipeCommand
import com.novelrealm.mobile.core.designsystem.gesture.NrSwipeRow
import com.novelrealm.mobile.core.designsystem.gesture.NrSwipeSpec
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import java.time.Instant
import kotlin.math.abs

/** The actions of a long press on a message, in their order, each only where it applies. */
internal data class BubbleCopy(private val labels: Map<Int, String>) {
    operator fun get(id: Int) = labels.getValue(id)
}

@Composable
internal fun bubbleCopy() = BubbleCopy(mapOf(
    R.string.messages_bubble_remove_for_me_label to stringResource(R.string.messages_bubble_remove_for_me_label),
    R.string.messages_bubble_reply_label to stringResource(R.string.messages_bubble_reply_label),
    R.string.messages_bubble_copy_label to stringResource(R.string.messages_bubble_copy_label),
    R.string.messages_bubble_edit_label to stringResource(R.string.messages_bubble_edit_label),
    R.string.messages_bubble_remove_for_everyone_label to
        stringResource(R.string.messages_bubble_remove_for_everyone_label),
    R.string.messages_bubble_report_label to stringResource(R.string.messages_bubble_report_label),
    R.string.messages_bubble_actions_description to stringResource(R.string.messages_bubble_actions_description),
    R.string.messages_bubble_react_label to stringResource(R.string.messages_bubble_react_label),
))

internal fun bubbleActions(item: BubbleItem, events: BubbleEvents, copy: BubbleCopy, now: Instant = Instant.now()):
    List<NrMenuItemSpec> {
    val msg = item.message
    val send = events.send
    val forMe = NrMenuItemSpec(copy[R.string.messages_bubble_remove_for_me_label],
        { send(ConversationAction.Remove(msg.id, false)) },
        Icons.Outlined.DeleteOutline, destructive = true)

    if (msg.removed) return listOf(forMe)

    val text = if (item.veil != null) null else
        msg.text?.takeIf { it.isNotBlank() } ?: msg.share?.quoteText?.takeIf { it.isNotBlank() }

    return listOfNotNull(
        NrMenuItemSpec(copy[R.string.messages_bubble_reply_label], { send(ConversationAction.Reply(msg)) },
            Icons.AutoMirrored.Outlined.Reply)
            .takeIf { item.canInteract },
        text?.let { NrMenuItemSpec(copy[R.string.messages_bubble_copy_label], { events.copy(it) },
            Icons.Outlined.ContentCopy) },
        NrMenuItemSpec(copy[R.string.messages_bubble_edit_label], { send(ConversationAction.Edit(msg)) },
            Icons.Outlined.Edit)
            .takeIf { item.mine && item.canInteract && msg.editable(now) },
        NrMenuItemSpec(copy[R.string.messages_bubble_remove_for_everyone_label],
            { send(ConversationAction.Remove(msg.id, true)) },
            Icons.AutoMirrored.Outlined.Undo, destructive = true).takeIf { item.mine && item.canUnsend },
        forMe,
        NrMenuItemSpec(copy[R.string.messages_bubble_report_label],
            { send(ConversationAction.OpenReport(msg.id)) }, Icons.Outlined.OutlinedFlag)
            .takeIf { !item.mine },
    )
}

/** Inward only: the other member's bubbles slide towards the end, yours towards the start, past 56 dp. */
@Composable
internal fun SwipeToReply(item: BubbleItem, events: BubbleEvents, modifier: Modifier = Modifier,
    content: @Composable () -> Unit) {
    val reply = NrSwipeCommand(stringResource(R.string.messages_bubble_reply_label),
        Icons.AutoMirrored.Outlined.Reply) {
        events.send(ConversationAction.Reply(item.message))
    }

    NrSwipeRow(NrSwipeSpec(item.message.clientId?.toString() ?: item.message.id,
        start = reply.takeUnless { item.mine }, end = reply.takeIf { item.mine }, enabled = item.canInteract,
        hasActionMenu = true, activationDistance = NrSpace.hero + NrSpace.sm, background = { _, offset, threshold ->
            ReplyHint(offset, threshold)
        }), modifier, content)
}

@Composable
private fun BoxScope.ReplyHint(offset: Float, threshold: Float) {
    if (offset == 0f) return

    val progress = (abs(offset) / threshold).coerceIn(0f, 1f)
    val grown = HINT_START + (1 - HINT_START) * progress

    Box(Modifier.align(if (offset > 0) Alignment.CenterStart else Alignment.CenterEnd)
        .padding(horizontal = NrSpace.md).size(NrSize.iconState).clearAndSetSemantics {}
        .graphicsLayer { alpha = grown; scaleX = grown; scaleY = grown }
        .background(MaterialTheme.colorScheme.surfaceVariant, NrShape.circle), contentAlignment = Alignment.Center) {
        NrIcon(NrIconSpec(Icons.AutoMirrored.Outlined.Reply, null), Modifier.size(NrSize.iconMeta),
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private const val HINT_START = 0.5f
