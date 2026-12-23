package com.novelrealm.mobile.core.ui.comment.thread

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.Dp
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerLine
import com.novelrealm.mobile.core.ui.comment.message.CommentActions
import com.novelrealm.mobile.core.ui.comment.message.CommentAppearance
import com.novelrealm.mobile.core.ui.comment.message.CommentBody
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.core.ui.gif.GifFavoriteHearts

private const val RAIL_ALPHA = 0.12f

private val RootAvatarSize = NrSocialGeometry.rootAvatar
internal val ReplyAvatarSize = NrSpace.xxl
private val AvatarGap = NrSpace.md
private val DefaultContentInset = NrSpace.lg

/** The top padding of a message, from which the rails measure where its avatar lies. */
internal val RowTopPadding = NrSpace.md
internal val RailStroke = NrSocialGeometry.threadRail
internal val RailGap = NrSpace.xs

/**
 * What a thread lets the reader do. Each callback receives the message aimed at and the root of its thread: replying
 * to a reply stays in the same thread on the server, but the person aimed at is the one to mention, then notify.
 */
data class CommentThreadActions(
    val onReply: (target: ThreadComment, root: ThreadComment) -> Unit,
    /** Null where the surface cannot delete, as a thread opened from the inbox. */
    val onDelete: ((comment: ThreadComment, root: ThreadComment) -> Unit)?,
    val onOpenUser: (Long) -> Unit,
    /** Null where the surface cannot edit, as passage messages: the action then disappears instead of failing. */
    val onEdit: ((comment: ThreadComment, root: ThreadComment) -> Unit)? = null,
    /** Null disables reactions. The same call sets or removes an emoji: the server decides from its state. */
    val onToggleReaction: ((comment: ThreadComment, root: ThreadComment, emoji: String) -> Unit)? = null,
    /** Null hides the thumbs. The value is +1 or -1; the server decides whether it sets, switches or removes it. */
    val onVote: ((comment: ThreadComment, root: ThreadComment, value: Int) -> Unit)? = null,
    val onHighlightShown: () -> Unit = {},
    val onSeen: ((Long) -> Unit)? = null,
    /** The reader's emoji, for the quick bar and the picker of the reactions. */
    val palette: ReactionPalette = ReactionPalette(),
    /** Opens the list of who reacted to a message; null lets the summary of the reactions open the quick bar. */
    val onShowReactions: ((commentId: Long) -> Unit)? = null,
    /** The hearts on the GIFs of the messages; null shows none. */
    val gifFavorites: GifFavoriteHearts? = null,
)

/**
 * How a thread is painted. The thread takes the reader's text colour rather than the Material palette: the reader has
 * its own backgrounds (sepia, OLED) on which Material surfaces would look laid over the page. [contentInset] is the
 * side margin of the content only, so that the press highlight still runs from edge to edge.
 */
data class CommentThreadStyle(
    val foreground: Color = Color.Unspecified,
    val contentInset: Dp = DefaultContentInset,
    val editor: ThreadEditor? = null,
)

data class ThreadEditor(val commentId: Long, val replacing: Boolean, val content: @Composable () -> Unit)

@Composable
fun CommentThread(
    root: ThreadComment,
    actions: CommentThreadActions,
    modifier: Modifier = Modifier,
    style: CommentThreadStyle = CommentThreadStyle(),
) =
    materialAppearance().CommentThread(root, actions, modifier, style)

@Composable
fun NrAppearance.CommentThread(
    root: ThreadComment,
    actions: CommentThreadActions,
    modifier: Modifier = Modifier,
    style: CommentThreadStyle = CommentThreadStyle(),
) {
    val appearance = this

    val foreground = style.foreground.takeOrElse { MaterialTheme.colorScheme.onSurface }
    val geometry = ThreadGeometry(style.contentInset, foreground.copy(alpha = RAIL_ALPHA), style.editor)
    var revealed by rememberSaveable(root.id, root.spoiler, root.deleted) { mutableStateOf(false) }
    val veil = root.veil(revealed)
    val hasReplies = root.replies.isNotEmpty() && veil == null

    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = if (hasReplies) Modifier.railBelowRootAvatar(geometry) else Modifier) {
            appearance.ThreadRow(
                comment = root,
                replyTo = null,
                appearance = CommentAppearance(foreground, RootAvatarSize, style.contentInset, style.editor),
                actions = actions.boundTo(root, root).copy(onRevealed = { revealed = true }),
            )
        }

        if (hasReplies) {
            appearance.ThreadReplies(root, actions, foreground, geometry)
        } else if (veil != null && root.deleted && root.replies.isNotEmpty()) {
            NrSpoilerLine(veil, { revealed = true },
                Modifier.padding(start = geometry.textColumn, end = geometry.contentInset, bottom = NrSpace.sm))
        }
    }
}

private val NoCommentActions = CommentActions(onReply = {}, onOpenUser = {}, onDelete = null, onEdit = null,
    onToggleReaction = null, onVote = null)

/** What one message lets the reader do, bound to that message and its root: only its author edits and deletes it. */
internal fun CommentThreadActions.boundTo(comment: ThreadComment, root: ThreadComment): CommentActions =
    if (comment.deleted) NoCommentActions else actionsFor(comment, root)

private fun CommentThreadActions.actionsFor(comment: ThreadComment, root: ThreadComment) = CommentActions(
    onReply = { onReply(comment, root) },
    onOpenUser = onOpenUser,
    onDelete = onDelete?.takeIf { comment.mine }?.let { delete -> { delete(comment, root) } },
    onEdit = onEdit?.takeIf { comment.mine }?.let { edit -> { edit(comment, root) } },
    onToggleReaction = onToggleReaction?.let { toggle -> { emoji -> toggle(comment, root, emoji) } },
    onVote = onVote?.let { vote -> { value -> vote(comment, root, value) } },
    onHighlightShown = onHighlightShown,
    onSeen = onSeen?.let { seen -> { seen(comment.id) } },
    palette = palette,
    onShowReactions = onShowReactions?.let { show -> { show(comment.id) } },
    gifHeart = gifFavorites?.heartOf(comment.gif),
)

@Composable
internal fun NrAppearance.ThreadRow(comment: ThreadComment, replyTo: String?, appearance: CommentAppearance,
    actions: CommentActions) {
    val active = appearance.editor?.takeIf { it.commentId == comment.id && !comment.deleted }
    Column {
        if (active?.replacing != true) this@ThreadRow.CommentBody(comment, replyTo, appearance, actions)
        active?.content?.invoke()
    }
}

internal class ThreadGeometry(val contentInset: Dp, val railColor: Color, val editor: ThreadEditor?) {
    val railX: Dp = contentInset + RootAvatarSize / 2
    val textColumn: Dp = contentInset + RootAvatarSize + AvatarGap
}

private fun Modifier.railBelowRootAvatar(geometry: ThreadGeometry): Modifier = drawBehind {
    val x = geometry.railX.toPx()

    drawLine(
        color = geometry.railColor,
        start = Offset(x, (RowTopPadding + RootAvatarSize + RailGap).toPx()),
        end = Offset(x, size.height),
        strokeWidth = RailStroke.toPx(),
        cap = StrokeCap.Round,
    )
}
