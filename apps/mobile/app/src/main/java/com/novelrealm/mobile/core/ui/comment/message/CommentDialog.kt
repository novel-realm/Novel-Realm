package com.novelrealm.mobile.core.ui.comment.message

import com.novelrealm.mobile.core.ui.report.reporting
import com.novelrealm.mobile.core.ui.report.ReportTarget
import com.novelrealm.client.model.Target as ReportKind
import androidx.compose.material.icons.outlined.Flag
import android.content.ClipData
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.menu.NrMenu
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.comment.reaction.QuickReactions
import com.novelrealm.mobile.core.ui.comment.reaction.reactionTarget
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionTarget
import com.novelrealm.mobile.core.ui.emoji.picker.EmojiPickerSheet
import kotlinx.coroutines.launch

internal enum class CommentDialogKind { ActionMenu, EmojiPicker }

@Stable
internal class CommentDialogState {
    var current by mutableStateOf<CommentDialogKind?>(null)
    var reactionsOpen by mutableStateOf(false)
    var likeBursts by mutableIntStateOf(0)
}

@Composable
internal fun rememberCommentDialogState(commentId: Long): CommentDialogState =
    remember(commentId) { CommentDialogState() }

@Composable
internal fun CommentDialogState.openActions(): () -> Unit {
    val haptics = rememberNrHaptics()

    return {
        haptics.longPress()
        current = CommentDialogKind.ActionMenu
    }
}

@Composable
internal fun CommentDialog(menu: CommentDialogState, comment: ThreadComment, actions: CommentActions,
    anchor: @Composable () -> Unit) =
    materialAppearance().CommentDialog(menu, comment, actions, anchor)

@Composable
internal fun NrAppearance.CommentDialog(menu: CommentDialogState, comment: ThreadComment, actions: CommentActions,
    anchor: @Composable () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val title = stringResource(R.string.ui_comment_title)
    val reports = reporting()
    val entries = commentMenuItems(comment, actions, context::getString) {
        scope.launch { clipboard.setClipEntry(ClipData.newPlainText(title, comment.body).toClipEntry()) }
    }

    val author = comment.userId
    val unavailable = comment.sending || comment.deleted || comment.authorDeleted
    val enabled = !unavailable && !comment.mine && reports.viewer != null
    val items = if (author == null || !enabled) entries else entries + NrMenuItemSpec(
        stringResource(R.string.common_report), {
        menu.current = null

        val kind = if (comment.passage) ReportKind.PASSAGE_COMMENT else ReportKind.CHAPTER_COMMENT
        reports.open(ReportTarget(kind, comment.id, author, comment.pseudo.orEmpty()))
    }, Icons.Outlined.Flag)

    val target = comment.reactionTarget(actions.onToggleReaction)
    val strip = actions.onToggleReaction?.let { menu.quickReactions(actions.palette, target) }
    val close = { menu.current = null }

    // The message stays composed under the picker: leaving it out emptied its place in the list behind the sheet.
    this@CommentDialog.NrMenu(NrMenuSpec(menu.current == CommentDialogKind.ActionMenu, items, title,
        preview = strip), onDismissRequest = close, anchor = anchor)

    if (menu.current == CommentDialogKind.EmojiPicker) {
        this@CommentDialog.EmojiPickerSheet(actions.palette, target.copy(onPick = { emoji ->
            close()
            target.onPick(emoji)
        }), onDismiss = close)
    }
}

/**
 * The quick reactions on top of the long-press menu, as Discord, Telegram and WhatsApp put them: a pick closes the menu
 * and toggles the emoji, « more » swaps the menu for the full picker.
 */
private fun CommentDialogState.quickReactions(
    palette: ReactionPalette,
    target: ReactionTarget,
): @Composable () -> Unit = {
    QuickReactions(
        palette = palette,
        target = target.copy(onPick = { emoji ->
            current = null
            target.onPick(emoji)
        }),
        onMore = { current = CommentDialogKind.EmojiPicker },
        modifier = Modifier.padding(horizontal = NrSpace.sm, vertical = NrSpace.xs),
    )
}

/** Reacting sits on top of the menu and both thumbs on the message itself, so the list keeps the rest only. */
internal fun commentMenuItems(comment: ThreadComment, actions: CommentActions, label: (Int) -> String,
    copy: () -> Unit): List<NrMenuItemSpec> =
    buildList {
        if (comment.deleted) return@buildList

        add(NrMenuItemSpec(label(R.string.ui_comment_reply_label), actions.onReply, Icons.AutoMirrored.Outlined.Reply))

        if (comment.body.isNotBlank()) add(
            NrMenuItemSpec(label(R.string.ui_comment_copy_text_label), copy, Icons.Outlined.ContentCopy))

        actions.onEdit?.let { add(NrMenuItemSpec(label(R.string.common_edit), it, Icons.Outlined.Edit)) }
        actions.onDelete?.let {
            add(NrMenuItemSpec(label(R.string.common_delete), it, Icons.Outlined.Delete, destructive = true))
        }
    }

/** What pressing the message itself does; a null gesture is not listened to. */
internal data class CommentGestures(
    val onLongPress: (() -> Unit)?,
    val onDoubleTap: (() -> Unit)? = null,
    /** The actions of the row offered to TalkBack on the message, so they need no gesture. */
    val accessibilityActions: List<CustomAccessibilityAction> = emptyList(),
)

/**
 * Long press opens the menu, double tap likes without ever withdrawing a like, and TalkBack gets the actions of the
 * row on the message itself.
 */
@Composable
internal fun CommentDialogState.gestures(comment: ThreadComment, actions: CommentActions): CommentGestures {
    val haptics = rememberNrHaptics()
    val like = actions.onVote?.let { vote ->
        {
            if (comment.myVote <= 0) vote(1)
            likeBursts++
            haptics.confirm()
        }
    }

    return CommentGestures(
        onLongPress = openActions(),
        onDoubleTap = like,
        accessibilityActions = accessibilityActions(actions),
    )
}

@Composable
private fun CommentDialogState.accessibilityActions(actions: CommentActions): List<CustomAccessibilityAction> =
    buildList {
        actions.onVote?.let { vote ->
            add(CustomAccessibilityAction(stringResource(R.string.ui_vote_like_description)) { vote(1); true })
            add(CustomAccessibilityAction(stringResource(R.string.ui_vote_dislike_description)) { vote(-1); true })
        }

        add(CustomAccessibilityAction(stringResource(R.string.ui_comment_reply_label)) { actions.onReply(); true })
        actions.onToggleReaction?.let {
            add(CustomAccessibilityAction(stringResource(R.string.ui_comment_react_label)) {
                reactionsOpen = true
                true
            })
        }
    }

/** A long press opens the menu, a double tap likes, as on Instagram and Threads; a single tap does nothing. */
@Composable
internal fun Modifier.commentGestures(gestures: CommentGestures, press: (Boolean) -> Unit): Modifier {
    val currentOnLongPress by rememberUpdatedState(gestures.onLongPress)
    val currentOnDoubleTap by rememberUpdatedState(gestures.onDoubleTap)
    val menuLabel = stringResource(R.string.ui_comment_actions_description)
    val listensToDoubleTap = gestures.onDoubleTap != null

    return if (gestures.onLongPress == null) this else {
        focusable().semantics {
            onLongClick(menuLabel) { currentOnLongPress?.invoke(); true }
            customActions = gestures.accessibilityActions
        }.onPreviewKeyEvent { event ->
            val menu = event.isMenuRelease()

            if (menu) currentOnLongPress?.invoke()
            menu
        }.pointerInput(listensToDoubleTap) {
            detectTapGestures(
                onPress = {
                    press(true)
                    tryAwaitRelease()
                    press(false)
                },
                onDoubleTap = if (listensToDoubleTap) ({ currentOnDoubleTap?.invoke() }) else null,
                onLongPress = { currentOnLongPress?.invoke() },
            )
        }
    }
}

/** The release of the menu key, or of Shift+F10, which open a menu as a long press does. */
private fun KeyEvent.isMenuRelease(): Boolean =
    type == KeyEventType.KeyUp && (key == Key.Menu || (key == Key.F10 && isShiftPressed))
