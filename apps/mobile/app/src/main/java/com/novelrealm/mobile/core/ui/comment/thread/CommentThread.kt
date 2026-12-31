package com.novelrealm.mobile.core.ui.comment.thread

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.Dp
import com.novelrealm.client.model.Target as ReportKind
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.comment.message.CommentActions
import com.novelrealm.mobile.core.ui.comment.message.CommentAppearance
import com.novelrealm.mobile.core.ui.comment.message.rememberVeil
import com.novelrealm.mobile.core.ui.comment.message.CommentBody
import com.novelrealm.mobile.core.ui.comment.message.CommentLook
import com.novelrealm.mobile.core.ui.comment.message.rememberCommentLook
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.core.ui.gif.GifFavoriteHearts

private val RootAvatarSize = NrSocialGeometry.rootAvatar
private val AvatarGap = NrSpace.md
private val DefaultContentInset = NrSpace.lg

/** The top padding of a message, from which the rails measure where its avatar lies. */
internal val RowTopPadding = NrSpace.md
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
    val onEdit: ((comment: ThreadComment, root: ThreadComment) -> Unit)? = null,
    val feedback: ThreadFeedback = ThreadFeedback.Reading(),
    val onVote: ((comment: ThreadComment, root: ThreadComment, value: Int) -> Unit)? = null,
    val onHighlightShown: () -> Unit = {},
    val onSeen: ((Long) -> Unit)? = null,
    /** The hearts on the GIFs of the messages; null shows none. */
    val gifFavorites: GifFavoriteHearts? = null,
    val reportKind: ReportKind = ReportKind.CHAPTER_COMMENT,
    val replyCounts: Map<Long, Int> = emptyMap(),
    val onShowReplies: (Long, Int) -> Unit = { _, _ -> },
    val writingTo: AddressedComment? = null,
)

sealed interface ThreadFeedback {
    data class Hearts(val onShowLikes: ((commentId: Long, count: Long) -> Unit)?) : ThreadFeedback

    data class Reading(
        val palette: ReactionPalette = ReactionPalette(),
        val onToggle: ((commentId: Long, emoji: String) -> Unit)? = null,
        val onShowReactions: ((commentId: Long) -> Unit)? = null,
    ) : ThreadFeedback
}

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

data class AddressedComment(val id: Long, val requester: BringIntoViewRequester)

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
    val look = actions.feedback.rememberCommentLook(foreground)
    val geometry = ThreadGeometry(style.contentInset, look, style.editor)
    val veil = root.rememberVeil()
    val hasReplies = veil.reason == null && root.replies.isNotEmpty()

    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = if (hasReplies) Modifier.railBelowRootAvatar(geometry) else Modifier) {
            appearance.ThreadRow(
                comment = root,
                replyTo = null,
                appearance = CommentAppearance(look, RootAvatarSize, style.contentInset, style.editor, veil),
                actions = actions.boundTo(root, root),
            )
        }

        if (hasReplies) {
            appearance.ThreadReplies(root, actions, geometry)
        }
    }
}

private val NoCommentActions = CommentActions(onReply = {}, onOpenUser = {}, onDelete = null, onEdit = null,
    feedback = ThreadFeedback.Reading(), onVote = null)

/** What one message lets the reader do, bound to that message and its root. */
internal fun CommentThreadActions.boundTo(comment: ThreadComment, root: ThreadComment): CommentActions =
    if (comment.deleted) NoCommentActions else actionsFor(comment, root)

private fun CommentThreadActions.actionsFor(comment: ThreadComment, root: ThreadComment) = CommentActions(
    onReply = { onReply(comment, root) },
    onOpenUser = onOpenUser,
    onDelete = onDelete?.takeIf { comment.mayRemove }?.let { delete -> { delete(comment, root) } },
    onEdit = onEdit?.takeIf { comment.mine }?.let { edit -> { edit(comment, root) } },
    feedback = feedback,
    onVote = onVote?.let { vote -> { value -> vote(comment, root, value) } },
    onHighlightShown = onHighlightShown,
    onSeen = onSeen?.let { seen -> { seen(comment.id) } },
    gifHeart = gifFavorites?.heartOf(comment.gif),
    reportKind = reportKind,
    requester = writingTo?.takeIf { it.id == comment.id }?.requester,
)

@Composable
internal fun NrAppearance.ThreadRow(comment: ThreadComment, replyTo: String?, appearance: CommentAppearance,
    actions: CommentActions) {
    val active = appearance.editor?.takeIf { it.commentId == comment.id && !comment.deleted }
    val modifier = actions.requester?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier

    Column(modifier) {
        if (active?.replacing != true) this@ThreadRow.CommentBody(comment, replyTo, appearance, actions)
        active?.content?.invoke()
    }
}

internal class ThreadGeometry(val contentInset: Dp, val look: CommentLook, val editor: ThreadEditor?) {
    val railX: Dp = contentInset + RootAvatarSize / 2
    val textColumn: Dp = contentInset + RootAvatarSize + AvatarGap
}

private fun Modifier.railBelowRootAvatar(geometry: ThreadGeometry): Modifier = drawBehind {
    val x = geometry.railX.toPx()

    drawLine(
        color = geometry.look.railColor,
        start = Offset(x, (RowTopPadding + RootAvatarSize + RailGap).toPx()),
        end = Offset(x, size.height),
        strokeWidth = geometry.look.railStroke.toPx(),
    )
}
