package com.novelrealm.mobile.feature.messages.draft

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.core.data.messageoutbox.MESSAGE_LIMIT
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrIconKind
import com.novelrealm.mobile.core.designsystem.keyboard.rememberKeyboardOpening
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerToggle
import com.novelrealm.mobile.core.ui.composer.ComposerBar
import com.novelrealm.mobile.core.ui.composer.ComposerBarActions
import com.novelrealm.mobile.core.ui.composer.ComposerBarContent
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.core.ui.mention.MentionEdit
import com.novelrealm.mobile.core.ui.mention.replaceMention
import com.novelrealm.mobile.feature.messages.bubble.previewWords
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import com.novelrealm.mobile.feature.messages.people.MentionLookup
import com.novelrealm.mobile.feature.messages.people.MessageMentionsPanel

private const val COMPOSER_LINES = 6
private val AccentBar = NrSocialGeometry.quoteRule
private val StripShape = NrShape.large.copy(
    bottomStart = CornerSize(NrSpace.none), bottomEnd = CornerSize(NrSpace.none),
)

internal data class MessageInput(val focus: FocusRequester, val drawerInset: IntState)

/** The field of a conversation: the strip of a reply or an edit, the attachment, the suggestions, then the bar. */
@Composable
internal fun MessageComposer(state: ConversationUiState, events: ComposerEvents, input: MessageInput,
    palette: ReactionPalette) {
    val chat = state.chat ?: return
    val draft = state.draft
    var focused by remember { mutableStateOf(false) }
    val editing = draft.editingId != null
    val mentions = remember(draft.editingId) { ComposerMentions() }

    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
        .padding(horizontal = NrSpace.sm, vertical = NrSpace.sm)) {
        DraftContext(state, events)
        AttachmentPreview(draft, events, Modifier.padding(horizontal = NrSpace.xs))

        if (state.canWrite) {
            MessageMentionsPanel(MentionLookup(mentions.typed, chat.member), { member ->
                mentions.pick(member.pseudo)?.let { events.send(ConversationAction.Mention(member, it)) }
            })
        }

        val content = ComposerBarContent(draft.text,
            stringResource(com.novelrealm.mobile.R.string.messages_compose_message_hint), null, MESSAGE_LIMIT,
            canSend = draft.valid && !state.busy, sending = state.busy, quickEmoji = focused,
            quickEmojiOpening = rememberKeyboardOpening(input.drawerInset.intValue > 0), palette = palette,
            maxLines = COMPOSER_LINES, mentionButton = false,
            sendLabel = stringResource(if (editing) com.novelrealm.mobile.R.string.messages_compose_save_label
                else com.novelrealm.mobile.R.string.messages_send_label), editing = editing,
            caret = mentions.caretIn(draft.text), privateMessage = true)
        val actions = ComposerBarActions({ text, caret ->
            mentions.typed = MentionEdit(text, caret)
            events.send(ConversationAction.Text(text))
        }, {
            mentions.typed = null
            events.send(ConversationAction.Send)
        }, leading = { AttachButton(!editing, events.attach) }, accessory = {
            if (draft.attached || draft.text.isNotBlank()) {
                NrSpoilerToggle(draft.spoiler) { events.send(ConversationAction.ToggleSpoiler) }
            }
        })

        ComposerBar(content, actions, input.focus, Modifier.onFocusChanged { focused = it.hasFocus })
    }
}

/** The text being typed with its caret, null once a name was picked or the message left, and the last name picked. */
@Stable
private class ComposerMentions {
    var typed by mutableStateOf<MentionEdit?>(null)
    private var picked by mutableStateOf<MentionEdit?>(null)

    /** The text with [pseudo] in place of the « @ » at the caret. */
    fun pick(pseudo: String): String? {
        val edit = typed?.let { replaceMention(it.text, it.caret, pseudo) } ?: return null

        picked = edit
        typed = null

        return edit.text
    }

    /** Right after the name just picked, else the end of [text]. */
    fun caretIn(text: String): Int = picked?.takeIf { it.text == text }?.caret ?: text.length
}

/** What the draft answers or edits, over the field: what it is in the accent, one line of it, and a cross. */
private data class DraftContextLine(val title: String, val excerpt: String?)

@Composable
private fun DraftContext(state: ConversationUiState, events: ComposerEvents) {
    val draft = state.draft
    val reply = draft.reply
    val peer = state.chat?.member
    val context = when {
        draft.editingId != null -> DraftContextLine(
            stringResource(com.novelrealm.mobile.R.string.messages_compose_editing), null)
        reply != null -> {
            val title = if (reply.senderId == peer?.id) {
                stringResource(com.novelrealm.mobile.R.string.messages_compose_reply_to, peer.pseudo)
            } else stringResource(com.novelrealm.mobile.R.string.messages_compose_reply_to_you)

            DraftContextLine(title, reply.previewWords())
        }
        else -> null
    }

    if (context != null) ContextStrip(context) { events.send(ConversationAction.CancelContext) }
}

/** As Instagram shows a reply in the making: an accent bar, the title in the accent, one line, the cross. */
@Composable
private fun ContextStrip(context: DraftContextLine, cancel: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    // The light raised surface is as white as the page under it: the light theme raises on the subtle grey.
    val fill = if (materialAppearance().dark) colors.surfaceContainerHigh else colors.surfaceVariant

    Row(Modifier.fillMaxWidth().padding(horizontal = NrSpace.xs).clip(StripShape).background(fill)
        .height(IntrinsicSize.Min).padding(start = NrSpace.md, top = NrSpace.sm, bottom = NrSpace.sm),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.sm + NrSpace.hair),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.fillMaxHeight().width(AccentBar).clip(NrShape.pill).background(colors.primary))

        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(NrSpace.hair)) {
            NrText(NrTextRole.Label, context.title,
                options = NrTextOptions(color = colors.primary, maxLines = 1, overflow = TextOverflow.Ellipsis))
            context.excerpt?.takeIf(String::isNotBlank)?.let {
                NrText(NrTextRole.Meta, it, options = NrTextOptions(color = colors.onSurfaceVariant, maxLines = 1,
                        overflow = TextOverflow.Ellipsis))
            }
        }

        NrIconButton(NrIconButtonSpec(stringResource(com.novelrealm.mobile.R.string.common_cancel),
            Icons.Outlined.Close), cancel)
    }
}

/** Editing an existing message keeps its attachment fixed. */
@Composable
private fun AttachButton(ready: Boolean, attach: () -> Unit) {
    val label = stringResource(com.novelrealm.mobile.R.string.messages_attachment_add_description)
    val status = if (ready) NrButtonStatus.Ready else NrButtonStatus.Disabled

    NrIconButton(NrIconButtonSpec(label, Icons.Outlined.Add, NrIconKind.Tonal, status), attach)
}
