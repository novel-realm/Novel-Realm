package com.novelrealm.mobile.feature.messages.bubble

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.designsystem.focusmenu.NrFocusMenu
import com.novelrealm.mobile.core.designsystem.focusmenu.NrFocusMenuSpec
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.shape.NrClusterPosition
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Opacity
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.date.LocalDay
import com.novelrealm.mobile.core.ui.date.chatClock
import com.novelrealm.mobile.core.ui.date.chatSentLabel
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionTarget
import com.novelrealm.mobile.core.ui.emoji.reaction.QuickReactionStrip
import com.novelrealm.mobile.core.ui.emoji.reaction.reactionActionLabel
import com.novelrealm.mobile.core.ui.gif.GifFavoriteHearts
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.ConversationNavigation
import com.novelrealm.mobile.feature.messages.conversation.cardVeil
import com.novelrealm.mobile.feature.messages.preview.accessibilityBody
import com.novelrealm.mobile.feature.messages.preview.accessibilitySender
import com.novelrealm.mobile.feature.messages.reaction.MessageReactionBadge
import com.novelrealm.mobile.feature.messages.reaction.reactionCounts
import com.novelrealm.mobile.feature.messages.thread.SendStatus

private const val BUBBLE_WIDTH = 0.8f
private const val HEART = "❤️"

/** A message of the timeline and what it needs to draw itself: its side, its cluster, the time when asked. */
internal data class BubbleItem(val message: DirectMessageResponse, val mine: Boolean, val position: NrClusterPosition,
    val peer: DirectMemberResponse, val canReply: Boolean, val day: LocalDay, val send: SendStatus = SendStatus.Sent,
    val timeShown: Boolean = false, val flashing: Boolean = false, val revealed: Boolean = false,
    val canUnsend: Boolean = true, val canHide: Boolean = true, val canRetry: Boolean = true,
    val canRework: Boolean = false, val canReact: Boolean = canReply, val outgoing: Boolean = false,
    /** The picture of the card on its way, until the server answers with its own. */
    val print: CardPrint? = null,
    private val live: Boolean = false) {
    private val present get() = !message.removed && message.id > 0
    val announce get() = live && present && !revealed && message.editedAt == null
    val editable get() = mine && present && (canReply || outgoing)
    val replyable get() = canReply && present
    val reactable get() = canReact && present
    val hasMenu get() = message.id > 0 || send == SendStatus.Failed || send == SendStatus.Waiting
}

internal data class BubbleEvents(val send: (ConversationAction) -> Unit, val nav: ConversationNavigation,
    val moreEmoji: (DirectMessageResponse) -> Unit,
    val reactors: (DirectMessageResponse) -> Unit, val copy: (String) -> Unit,
    val gifFavorites: GifFavoriteHearts? = null)

internal data class BubbleControls(val hold: () -> Unit, val reveal: () -> Unit)

private data class BubbleGestureAccessibility(
    val copy: BubbleCopy,
    val description: String,
    val controls: BubbleControls,
    val heart: CustomAccessibilityAction?,
)

private data class BubbleGestureSpec(
    val item: BubbleItem,
    val events: BubbleEvents,
    val accessibility: BubbleGestureAccessibility,
)

private fun BubbleItem.menuHeader(): UiText = when (send) {
    SendStatus.Sent -> chatSentLabel(message.createdAt, day)
    SendStatus.Failed -> UiText.Resource(R.string.messages_status_unsent)
    SendStatus.Waiting -> UiText.Resource(R.string.messages_status_waiting)
    SendStatus.Sending -> UiText.Resource(R.string.messages_status_sending)
}

/** A message: a long press lifts it with the quick reactions and its actions, a double tap puts a heart on it. */
@Composable
internal fun MessageBubble(item: BubbleItem, events: BubbleEvents, modifier: Modifier = Modifier) {
    val msg = item.message
    val copy = bubbleCopy()
    var held by rememberSaveable(msg.id, msg.removed) { mutableStateOf<Long?>(null) }
    val actions = bubbleActions(item, events, copy)
    val menu = held == msg.id && actions.isNotEmpty()
    val controls = BubbleControls(hold = { held = msg.id.takeIf { actions.isNotEmpty() } },
        reveal = { events.send(ConversationAction.Reveal(msg.id)) })

    val side = if (item.mine) Alignment.End else Alignment.Start

    SwipeToReply(item, events, modifier) {
        Column(Modifier.fillMaxWidth().flash(item.flashing).padding(horizontal = NrSpace.lg),
            horizontalAlignment = side) {
            msg.reply?.takeUnless { msg.removed }?.let { reply ->
                ReplyContext(reply, item) { events.send(ConversationAction.JumpToReply(reply.id)) }
            }

            Box(Modifier.fillMaxWidth(), contentAlignment = if (item.mine) Alignment.TopEnd else Alignment.TopStart) {
                Row(Modifier.widthAtMost(BUBBLE_WIDTH), verticalAlignment = Alignment.CenterVertically) {
                    if (item.send == SendStatus.Failed) FailedMark()

                    NrFocusMenu(NrFocusMenuSpec(menu, actions,
                        item.menuHeader().resolve(),
                        accessory = { QuickReactions(item, events) { held = null } }), { held = null }) {
                        ReactedBubble(item, events, copy, controls)
                    }
                }
            }

            TimeLine(item)
        }
    }
}

private fun Modifier.widthAtMost(fraction: Float): Modifier = layout { measurable, constraints ->
    val bounded = if (!constraints.hasBoundedWidth) constraints else {
        constraints.copy(maxWidth = (constraints.maxWidth * fraction).toInt().coerceAtLeast(constraints.minWidth))
    }

    val placeable = measurable.measure(bounded)

    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

@Composable
private fun FailedMark() {
    NrIcon(NrIconSpec(Icons.Outlined.ErrorOutline, null), Modifier.padding(end = NrSpace.xs).size(NrSize.iconMeta),
        tint = MaterialTheme.colorScheme.error)
}

@Composable
private fun ReactedBubble(item: BubbleItem, events: BubbleEvents, copy: BubbleCopy, controls: BubbleControls) {
    val msg = item.message
    val counts = msg.reactionCounts(item.peer.id)
    val who = item.accessibilitySender()
    val time = chatClock(msg.createdAt, item.day)
    val body = item.accessibilityBody()
    val description = stringResource(R.string.messages_bubble_accessibility_description, who, time, body)
    val heart = messageHeart(item, events, counts.any { it.mine && it.emoji == HEART })
    val accessibility = BubbleGestureAccessibility(copy, description, controls, heart)
    val gestures = BubbleGestureSpec(item, events, accessibility)

    Column(horizontalAlignment = if (item.mine) Alignment.End else Alignment.Start) {
        Box(Modifier.bubbleGestures(gestures)) { BubbleBody(item, events, controls) }

        MessageReactionBadge(counts, { events.reactors(msg) }, Modifier.align(Alignment.End))
    }
}

@Composable
private fun messageHeart(item: BubbleItem, events: BubbleEvents, mine: Boolean): CustomAccessibilityAction? {
    if (!item.reactable) return null

    val haptics = rememberNrHaptics()
    val label = reactionActionLabel(mine, events.nav.palette.nameOf(HEART))

    return CustomAccessibilityAction(label) {
        if (mine) haptics.tick() else haptics.confirm()
        events.send(ConversationAction.React(item.message, HEART))
        true
    }
}

/** A long press holds the message, a double tap hearts it, a tap opens what it carries; the actions, read aloud. */
@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.bubbleGestures(spec: BubbleGestureSpec) =
    combinedClickable(onLongClickLabel = spec.accessibility.copy[R.string.messages_bubble_actions_description]
        .takeIf { spec.item.hasMenu }, onLongClick = spec.accessibility.controls.hold.takeIf { spec.item.hasMenu },
        onDoubleClick = { spec.accessibility.heart?.action?.invoke() },
        onClick = {
            val item = spec.item

            if (item.message.cardVeil(item.mine, item.revealed) != null) spec.accessibility.controls.reveal()
            else if (item.message.id > 0) spec.events.send(ConversationAction.RevealTime(item.message.id))
        }).semantics {
        contentDescription = spec.accessibility.description
        customActions = accessibilityActions(spec.item, spec.events, spec.accessibility.copy) +
            listOfNotNull(spec.accessibility.heart)

        if (spec.item.announce) liveRegion = LiveRegionMode.Polite
    }

internal fun accessibilityActions(item: BubbleItem, events: BubbleEvents,
    copy: BubbleCopy): List<CustomAccessibilityAction> =
    bubbleActions(item, events, copy).map { CustomAccessibilityAction(it.label) { it.onClick(); true } } +
        listOfNotNull(CustomAccessibilityAction(copy[R.string.messages_bubble_react_label]) {
            events.moreEmoji(item.message); true
        }
            .takeIf { item.reactable })

@Composable
private fun QuickReactions(item: BubbleItem, events: BubbleEvents, close: () -> Unit) {
    if (!item.reactable) return

    val msg = item.message
    val target = ReactionTarget(msg.reactionCounts(item.peer.id), onPick = {
        close()
        events.send(ConversationAction.React(msg, it))
    })

    QuickReactionStrip(events.nav.palette, target, onMore = {
        close()
        events.moreEmoji(msg)
    })
}

@Composable
private fun TimeLine(item: BubbleItem) {
    val motion = materialAppearance().motion
    val time = chatClock(item.message.createdAt, item.day)
    val edited = item.message.editedAt != null && !item.message.removed
    val text = if (edited) {
        stringResource(R.string.messages_bubble_edited_time, time)
    } else time

    val spec = tween<IntSize>(if (motion == NrMotion.Full) Duration.normal else 0)

    AnimatedVisibility(item.timeShown || edited, enter = expandVertically(spec), exit = shrinkVertically(spec)) {
        NrText(NrTextRole.Meta, text, Modifier.padding(top = NrSpace.xs),
            NrTextOptions(color = MaterialTheme.colorScheme.onSurfaceVariant))
    }
}

/** The quick flash of the message a reply quote led to. */
@Composable
private fun Modifier.flash(active: Boolean): Modifier {
    val glow = remember { Animatable(0f) }
    val motion = materialAppearance().motion
    val color = MaterialTheme.colorScheme.primary

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect

        glow.animateTo(Opacity.pressed, if (motion == NrMotion.Full) tween(Duration.normal) else snap())
        glow.animateTo(0f, tween(Duration.pulse - Duration.normal, delayMillis = Duration.normal))
    }

    return drawBehind { if (glow.value > 0f) drawRect(color.copy(alpha = glow.value)) }
}
