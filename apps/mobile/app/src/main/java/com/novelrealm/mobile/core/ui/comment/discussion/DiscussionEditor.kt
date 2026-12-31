package com.novelrealm.mobile.core.ui.comment.discussion

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.sheet.AdaptiveSheet
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetPresence
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.composer.AttachedGifPreview
import com.novelrealm.mobile.core.ui.composer.ComposerContextBar
import com.novelrealm.mobile.core.ui.composer.ComposerContextContent
import com.novelrealm.mobile.core.ui.discussion.DiscussionError
import com.novelrealm.mobile.core.ui.gifpicker.picker.GifPickerPanel
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestions

private const val ACCESSORY_HEIGHT = 0.42f

@Composable
internal fun DiscussionComposerSheet(uiState: DiscussionUiState, events: DiscussionEvents) {
    val title = uiState.displayTitle.resolve()

    AdaptiveSheet(onDismissRequest = { events.send(DiscussionAction.CloseComposer) },
        enableImplicitDismiss = !uiState.isSending) {
        BackHandler(!uiState.isSending) { events.send(uiState.backAction()) }

        BoxWithConstraints(Modifier.fillMaxWidth().semantics { paneTitle = title }) {
            Column(Modifier.padding(vertical = NrSpace.sm)) {
                DiscussionEditor(uiState, events, this@BoxWithConstraints.maxHeight) {
                    uiState.sendError?.let { DiscussionError(it.resolve()) }
                }
            }
        }
    }
}

@Composable
internal fun DiscussionEditor(uiState: DiscussionUiState, events: DiscussionEvents, height: Dp,
    notice: @Composable () -> Unit = {}) {
    val onAction = events.send
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(uiState.target, uiState.gifPickerOpen) {
        if (!uiState.gifPickerOpen) {
            withFrameNanos { }
            focus.requestFocus()
            keyboard?.show()
        }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = NrSpace.md)) {
        Column(Modifier.heightIn(max = height * ACCESSORY_HEIGHT).verticalScroll(rememberScrollState())) {
            notice()
            composerContext(uiState.target, uiState.replySnippet()?.resolve())?.let {
                ComposerContextBar(ComposerContextContent(it.icon, uiState.displayTitle.resolve(), it.snippet),
                    onCancel = { onAction(DiscussionAction.CancelComposer) })
            }

            uiState.attachedGif?.let {
                AttachedGifPreview(it, onRemove = { onAction(DiscussionAction.RemoveGif) })
            }

            MentionSuggestions(uiState.mentions, onPick = { onAction(DiscussionAction.PickMention(it)) },
                onDismiss = { onAction(DiscussionAction.DismissMentions) })
        }

        ComposerInputRow(uiState, events, focus)
    }

    NrSheetPresence(Unit.takeIf { uiState.gifPickerOpen }, { onAction(DiscussionAction.CloseGifPicker) }) { _, exit ->
        GifPickerPanel(uiState.picker, { onAction(DiscussionAction.Picker(it)) },
            { onAction(DiscussionAction.AttachGif(it)) }, exit)
    }
}

internal fun DiscussionUiState.backAction(): DiscussionAction = when {
    gifPickerOpen -> DiscussionAction.CloseGifPicker
    mentions.isOpen -> DiscussionAction.DismissMentions
    else -> DiscussionAction.CloseComposer
}

internal val DiscussionUiState.displayTitle: UiText
    get() = when {
        targetDeleted -> UiText.Resource(R.string.ui_comment_deleted_message)
        reply != null && replyName == null && input != null -> UiText.Resource(input.replyFallback)
        else -> composerTitle(target)
    }

internal fun composerTitle(target: ComposerTarget): UiText = when (target) {
    ComposerTarget.NewThread -> UiText.Resource(R.string.reader_comment_add_label)
    is ComposerTarget.Reply -> target.toPseudo?.let {
        UiText.Resource(R.string.reader_comment_reply_label, listOf(it))
    } ?: UiText.Resource(R.string.reader_comment_reply_thread_label)
    is ComposerTarget.Edit -> UiText.Resource(R.string.reader_comment_edit_label)
}

internal fun composerPlaceholder(target: ComposerTarget): UiText = when (target) {
    ComposerTarget.NewThread -> UiText.Resource(R.string.reader_comment_add_hint)
    is ComposerTarget.Reply -> UiText.Resource(R.string.reader_comment_reply_hint)
    is ComposerTarget.Edit -> UiText.Resource(R.string.reader_comment_edit_hint)
}

internal data class CommentComposerContext(val icon: ImageVector, val title: UiText, val snippet: String?)

internal fun composerContext(target: ComposerTarget, replySnippet: String? = null): CommentComposerContext? =
    when (target) {
        ComposerTarget.NewThread -> null
        is ComposerTarget.Reply -> CommentComposerContext(Icons.AutoMirrored.Filled.Reply, composerTitle(target),
            replySnippet)
        is ComposerTarget.Edit -> CommentComposerContext(Icons.Outlined.Edit, composerTitle(target), null)
    }

internal fun DiscussionUiState.replySnippet(): UiText? {
    val reply = target as? ComposerTarget.Reply ?: return null
    val answered = threads.message(reply.toCommentId)

    return if (targetDeleted) null else answered?.snippet(reply.markedIn(threads))
}

private fun ThreadComment.snippet(marked: Boolean): UiText? = when {
    deleted -> null
    marked -> UiText.Resource(R.string.ui_preview_spoiler_hidden)
    body.isNotBlank() -> UiText.Raw(body)
    gif != null -> UiText.Resource(R.string.ui_gif_label)
    else -> null
}
