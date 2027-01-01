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
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.image.excerpt
import com.novelrealm.mobile.core.data.card.prints.image.toCardPrint
import com.novelrealm.mobile.core.data.language.writtenIn
import com.novelrealm.mobile.core.data.passage.printedQuote
import com.novelrealm.mobile.core.designsystem.gesture.NrSwipeCommand
import com.novelrealm.mobile.core.designsystem.gesture.NrSwipeRow
import com.novelrealm.mobile.core.designsystem.gesture.NrSwipeSpec
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.ui.activity.photos
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.cardVeil
import com.novelrealm.mobile.feature.messages.thread.SendStatus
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
    R.string.common_retry to stringResource(R.string.common_retry),
    R.string.common_delete to stringResource(R.string.common_delete),
))

internal fun bubbleActions(item: BubbleItem, events: BubbleEvents, copy: BubbleCopy):
    List<NrMenuItemSpec> = when {
    item.send != SendStatus.Sent -> unsentActions(item, events, copy)
    item.message.removed -> listOfNotNull(removeForMe(item, events, copy))
    else -> sentActions(item, events, copy)
}

private fun removeForMe(item: BubbleItem, events: BubbleEvents, copy: BubbleCopy) =
    NrMenuItemSpec(copy[R.string.messages_bubble_remove_for_me_label],
        { events.send(ConversationAction.Remove(item.message.id, false)) },
        Icons.Outlined.DeleteOutline, destructive = true).takeIf { item.canHide }

private fun sentActions(item: BubbleItem, events: BubbleEvents, copy: BubbleCopy):
    List<NrMenuItemSpec> {
    val msg = item.message
    val send = events.send

    return listOfNotNull(
        NrMenuItemSpec(copy[R.string.messages_bubble_reply_label], { send(ConversationAction.Reply(msg)) },
            Icons.AutoMirrored.Outlined.Reply)
            .takeIf { item.replyable },
        copyAction(item, events, copy),
        NrMenuItemSpec(copy[R.string.messages_bubble_edit_label], { send(ConversationAction.Edit(msg)) },
            Icons.Outlined.Edit)
            .takeIf { item.editable },
        NrMenuItemSpec(copy[R.string.messages_bubble_remove_for_everyone_label],
            { send(ConversationAction.Remove(msg.id, true)) },
            Icons.AutoMirrored.Outlined.Undo, destructive = true).takeIf { item.mine && item.canUnsend },
        removeForMe(item, events, copy),
        NrMenuItemSpec(copy[R.string.messages_bubble_report_label],
            { send(ConversationAction.OpenReport(msg.id)) }, Icons.Outlined.OutlinedFlag)
            .takeIf { !item.mine },
    )
}

private fun copyAction(item: BubbleItem, events: BubbleEvents, copy: BubbleCopy): NrMenuItemSpec? {
    val message = item.message
    val share = message.share
    val attachment = when {
        share?.quoteText != null -> (item.print ?: share.print?.toCardPrint())
            .excerpt(share.quoteText, share.novelRef?.writtenIn)
        item.send == SendStatus.Sent -> null
        share != null -> listOfNotNull(share.novelTitle, share.chapterTitle ?: share.chapterNumber).joinToString(" · ")
        message.gifUrl != null -> message.gifUrl
        message.cardVeil(item.mine, item.revealed) != null -> null
        else -> message.post?.post?.let { post ->
            val content = post.content

            listOfNotNull(content?.text, post.printedQuote, content?.reviewText, post.book?.title, content?.gif?.url)
                .plus(content?.photos.orEmpty().map { it.url }).joinToString("\n")
        }
    }

    val text = listOfNotNull(attachment, message.text).filter { it.isNotBlank() }.joinToString("\n")
        .ifBlank { null }

    return text?.takeIf { item.veil == null }?.let {
        NrMenuItemSpec(copy[R.string.messages_bubble_copy_label], { events.copy(it) }, Icons.Outlined.ContentCopy)
    }
}

/**
 * What a message the server does not have offers: a copy, and unless it is leaving, a correction or its deletion. Only
 * a refused one is sent again by hand: one that waits does so on its own.
 */
private fun unsentActions(item: BubbleItem, events: BubbleEvents, copy: BubbleCopy): List<NrMenuItemSpec> {
    val send = events.send
    val copying = copyAction(item, events, copy)
    val key = item.message.clientId?.takeIf { item.send != SendStatus.Sending } ?: return listOfNotNull(copying)

    return listOfNotNull(
        NrMenuItemSpec(copy[R.string.common_retry], { send(ConversationAction.Retry(key)) }, Icons.Outlined.Refresh)
            .takeIf { item.canRetry && item.send == SendStatus.Failed },
        NrMenuItemSpec(copy[R.string.messages_bubble_edit_label], { send(ConversationAction.Rework(key)) },
            Icons.Outlined.Edit).takeIf { item.canRework },
        copying,
        NrMenuItemSpec(copy[R.string.common_delete], { send(ConversationAction.Discard(key)) },
            Icons.Outlined.DeleteOutline, destructive = true),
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
        start = reply.takeUnless { item.mine }, end = reply.takeIf { item.mine }, enabled = item.replyable,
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
