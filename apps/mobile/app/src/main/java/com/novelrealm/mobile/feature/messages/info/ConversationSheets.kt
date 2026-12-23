package com.novelrealm.mobile.feature.messages.info

import android.content.ClipData
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import com.novelrealm.client.model.MessageKind
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.core.ui.comment.reaction.ReactorsDetails
import com.novelrealm.mobile.core.ui.comment.reaction.ReactorsSheet
import com.novelrealm.mobile.core.ui.comment.reaction.ReactorsSheetActions
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionTarget
import com.novelrealm.mobile.core.ui.emoji.picker.EmojiPickerSheet
import com.novelrealm.mobile.feature.messages.bubble.BubbleEvents
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import com.novelrealm.mobile.feature.messages.preview.avatar
import com.novelrealm.mobile.feature.messages.reaction.reactionCounts
import com.novelrealm.mobile.feature.messages.reaction.reactors
import com.novelrealm.mobile.feature.messages.sharing.AttachSheet
import com.novelrealm.mobile.feature.messages.sharing.SharePickerEvents
import com.novelrealm.mobile.feature.messages.sharing.SharePickerPanel
import kotlinx.coroutines.launch

/** The one sheet or overlay a conversation shows at a time. */
internal sealed interface ConversationOverlay {
    val key: String

    data object Info : ConversationOverlay { override val key = "info" }
    data object Block : ConversationOverlay { override val key = "block" }
    data object Attach : ConversationOverlay { override val key = "attach" }
    data object Gif : ConversationOverlay { override val key = "gif" }
    data class Share(val kind: MessageKind) : ConversationOverlay { override val key = "share:${kind.name}" }
    data class Emoji(val messageId: Long) : ConversationOverlay { override val key = "emoji:$messageId" }
    data class Reactors(val messageId: Long) : ConversationOverlay { override val key = "reactors:$messageId" }

    companion object {
        fun parse(key: String): ConversationOverlay? {
            val (name, value) = key.split(":", limit = 2).let { it[0] to it.getOrNull(1) }

            return when (name) {
                "info" -> Info
                "block" -> Block
                "attach" -> Attach
                "gif" -> Gif
                "share" -> MessageKind.entries.firstOrNull { it.name == value }?.let(::Share)
                "emoji" -> value?.toLongOrNull()?.let(::Emoji)
                "reactors" -> value?.toLongOrNull()?.let(::Reactors)
                else -> null
            }
        }
    }
}

/** The overlay open, kept across a rotation. */
@Stable
internal class OverlayState(private val read: () -> String, private val write: (String) -> Unit) {
    val current: ConversationOverlay? get() = ConversationOverlay.parse(read())

    fun open(overlay: ConversationOverlay) = write(overlay.key)

    fun close() = write("")
}

@Composable
internal fun rememberOverlayState(): OverlayState {
    var key by rememberSaveable { mutableStateOf("") }

    return remember { OverlayState({ key }, { key = it }) }
}

/** The clipboard handles visible feedback. Keep the confirming tick after the write succeeds. */
@Composable
internal fun rememberCopy(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val label = stringResource(com.novelrealm.mobile.R.string.messages_compose_message_hint)
    val scope = rememberCoroutineScope()
    val haptics = rememberNrHaptics()

    return { text ->
        scope.launch {
            clipboard.setClipEntry(ClipData.newPlainText(label, text).toClipEntry())
            haptics.confirm()
        }
    }
}

/** What the sheet serves, the field or the reactions, may close while it is open. */
private fun ConversationUiState.closes(overlay: ConversationOverlay?) = when (overlay) {
    ConversationOverlay.Attach, is ConversationOverlay.Share, ConversationOverlay.Gif -> !canWrite
    is ConversationOverlay.Emoji -> !canReact
    else -> false
}

/**
 * A block that failed says why under its sheet, which closes for the notice to show. The failures are counted because
 * one that comes back at once leaves no moment where the block is seen under way.
 */
@Composable
internal fun CloseOnRefusedBlock(refusals: Int, close: () -> Unit) {
    var seen by remember { mutableIntStateOf(refusals) }

    SideEffect(refusals) {
        if (refusals != seen) close()

        seen = refusals
    }
}

@Composable
internal fun ConversationSheets(state: ConversationUiState, overlay: OverlayState, events: BubbleEvents) {
    val open = overlay.current

    val send = events.send
    val close = { overlay.close() }

    CloseOnRefusedBlock(state.refusedBlocks, close)

    if (state.closes(open)) return

    when (open) {
        ConversationOverlay.Info, ConversationOverlay.Block -> ConversationInfoSheet(state,
            if (open == ConversationOverlay.Block) InfoStep.Block else if (state.reportStep != null) InfoStep.Report
            else InfoStep.Menu, InfoSheetEvents(send, { step -> overlay.open(stepOverlay(step)) },
                { state.chat?.member?.id?.let(events.nav.onMember) }, events.nav.onSettings, close))
        ConversationOverlay.Attach -> AttachSheet(state.gifAvailable, { kind ->
            if (kind == null) overlay.open(ConversationOverlay.Gif) else overlay.open(ConversationOverlay.Share(kind))
        }, close)
        is ConversationOverlay.Share -> SharePickerPanel(open.kind, SharePickerEvents({ kind, card ->
            send(ConversationAction.Share(kind, card))
            close()
        }, { overlay.open(ConversationOverlay.Attach) }, close))
        is ConversationOverlay.Emoji -> MessageEmojiSheet(state, open.messageId, events, close)
        is ConversationOverlay.Reactors -> MessageReactorsSheet(state, open.messageId, events, close)
        else -> MessageReportSheet(state, send) { overlay.open(ConversationOverlay.Block) }
    }
}

private fun stepOverlay(step: InfoStep) = if (step == InfoStep.Block) ConversationOverlay.Block
    else ConversationOverlay.Info

@Composable
private fun MessageEmojiSheet(state: ConversationUiState, id: Long, events: BubbleEvents, close: () -> Unit) {
    val message = state.messages.firstOrNull { it.id == id } ?: return
    val peer = state.chat?.member ?: return

    EmojiPickerSheet(events.palette, ReactionTarget(message.reactionCounts(peer.id), onPick = {
        events.send(ConversationAction.React(message, it))
        close()
    }), close)
}

@Composable
private fun MessageReactorsSheet(state: ConversationUiState, id: Long, events: BubbleEvents, close: () -> Unit) {
    val message = state.messages.firstOrNull { it.id == id } ?: return
    val peer = state.chat?.member ?: return

    val meLabel = stringResource(com.novelrealm.mobile.R.string.messages_bubble_you_label)
    ReactorsSheet(ReactorsDetails(message.reactors(peer, state.author, meLabel)), ReactorsSheetActions({ member ->
        close()
        events.nav.onMember(member)
    }, {}, close, canOpen = { !state.readOnly || it != peer.id }))
}

/** The report of one message, from its long press, as a sheet of its own. */
@Composable
private fun MessageReportSheet(state: ConversationUiState, send: (ConversationAction) -> Unit, block: () -> Unit) {
    val step = state.reportStep?.takeIf { it.messageId != null } ?: return
    val peer = state.chat?.member?.avatar()?.displayName().orEmpty()

    MessageReportPanel(step, peer, ReportEvents({ send(ConversationAction.Report(it)) }, {
        send(ConversationAction.DismissReport)
        block()
    }, { send(ConversationAction.DismissReport) }, canBlock = !state.readOnly))
}
