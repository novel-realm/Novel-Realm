package com.novelrealm.mobile.core.ui.comment.message

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.Dp
import com.novelrealm.client.model.Target as ReportKind
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.highlight.rememberArrivalFlash
import com.novelrealm.mobile.core.designsystem.motion.rememberEntrance
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.commentBody
import com.novelrealm.mobile.core.ui.comment.actions.ActionHeight
import com.novelrealm.mobile.core.ui.comment.actions.ActionPadding
import com.novelrealm.mobile.core.ui.comment.actions.CommentActionRow
import com.novelrealm.mobile.core.ui.comment.actions.CommentActionRowSpec
import com.novelrealm.mobile.core.ui.comment.reaction.CommentReactionSummary
import com.novelrealm.mobile.core.ui.comment.reaction.ReactionSlot
import com.novelrealm.mobile.core.ui.comment.reaction.reactionTarget
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.comment.thread.ThreadEditor
import com.novelrealm.mobile.core.ui.discussion.SpoilerGuard
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.core.ui.gif.CommentGif
import com.novelrealm.mobile.core.ui.gif.GifHeart
import com.novelrealm.mobile.core.ui.mention.MentionGestures
import com.novelrealm.mobile.core.ui.mention.MentionStyle
import com.novelrealm.mobile.core.ui.mention.MentionText
import com.novelrealm.mobile.core.ui.mention.MentionedText
import com.novelrealm.mobile.core.ui.visibility.onContentVisible

private const val PRESSED_SCALE = 0.985f
private const val PRESSED_HIGHLIGHT_ALPHA = 0.05f
private const val PRESS_HIGHLIGHT_MILLIS = 120
private const val ARRIVAL_HIGHLIGHT_ALPHA = 0.14f
private const val TOMBSTONE_AVATAR_ALPHA = 0.07f
private const val TOMBSTONE_TEXT_ALPHA = 0.45f
private const val BODY_TEXT_ALPHA = 0.9f

private val AvatarGap = NrSpace.md
private val EntranceOffset = NrSocialGeometry.entryOffset

/** How one message is painted inside its thread. */
internal data class CommentAppearance(
    val foreground: Color,
    val avatarSize: Dp,
    val contentInset: Dp,
    val editor: ThreadEditor? = null,
)

/** What one message lets the reader do, bound to that message; a null action is not offered. */
internal data class CommentActions(
    val onReply: () -> Unit,
    val onOpenUser: (Long) -> Unit,
    val onDelete: (() -> Unit)?,
    val onEdit: (() -> Unit)?,
    val onToggleReaction: ((emoji: String) -> Unit)?,
    val onVote: ((value: Int) -> Unit)?,
    val onHighlightShown: () -> Unit = {},
    val onSeen: (() -> Unit)? = null,
    val palette: ReactionPalette = ReactionPalette(),
    val onShowReactions: (() -> Unit)? = null,
    val gifHeart: GifHeart? = null,
    val reportKind: ReportKind = ReportKind.CHAPTER_COMMENT,
    val requester: BringIntoViewRequester? = null,
)

/** One message of a thread, or the tombstone of a deleted one whose replies still live. */
@Composable
internal fun NrAppearance.CommentBody(
    comment: ThreadComment,
    replyTo: String?,
    appearance: CommentAppearance,
    actions: CommentActions,
) {
    val theme = this

    if (comment.sending) {
        Column(Modifier.padding(horizontal = appearance.contentInset, vertical = NrSpace.sm)
            .semantics { liveRegion = LiveRegionMode.Polite }) {
            NrText(NrTextRole.Meta, stringResource(R.string.ui_comment_sending_state))
            theme.CommentContent(comment, appearance.foreground, AuthorGestures(actions.onOpenUser, null), null)
        }
    } else if (comment.deleted) {
        DeletedComment(appearance)
    } else {
        key(comment.id) {
            theme.LiveComment(comment, replyTo, appearance, actions)
        }
    }
}

@Composable
private fun DeletedComment(appearance: CommentAppearance) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = appearance.contentInset, vertical = NrSpace.sm),
    ) {
        Box(
            modifier = Modifier
                .size(appearance.avatarSize)
                .clip(CircleShape)
                .background(appearance.foreground.copy(alpha = TOMBSTONE_AVATAR_ALPHA)),
        )

        Spacer(Modifier.width(AvatarGap))
        NrText(NrTextRole.Detail, stringResource(R.string.ui_comment_deleted_message),
            options = NrTextOptions(fontStyle = FontStyle.Italic,
                color = appearance.foreground.copy(alpha = TOMBSTONE_TEXT_ALPHA)))
    }
}

@Composable
private fun NrAppearance.LiveComment(
    comment: ThreadComment,
    replyTo: String?,
    appearance: CommentAppearance,
    actions: CommentActions,
) {
    var revealed by rememberSaveable(comment.id, comment.spoiler) { mutableStateOf(false) }
    val veil = comment.veil(revealed)
    val menu = rememberCommentDialogState(comment.id)
    val gestures = if (veil == null) menu.gestures(comment, actions) else CommentGestures(onLongPress = null)
    val author = AuthorGestures(actions.onOpenUser, gestures.onLongPress)
    val onSeen = actions.onSeen.takeIf { veil == null }

    this@LiveComment.CommentDialog(menu, comment, actions) {
        this@LiveComment.PressableRow(
            appearance = appearance,
            gestures = gestures,
            onArrivalFinish = if (comment.highlighted) actions.onHighlightShown else null,
        ) {
            this@LiveComment.CommentAvatar(comment, appearance, author)
            Spacer(Modifier.width(AvatarGap))
            Column(modifier = Modifier.weight(1f).onContentVisible(comment, onSeen)) {
                CommentHeaderLine(comment, replyTo, appearance.foreground, author)
                SpoilerGuard(veil, { revealed = true }, Modifier.padding(top = NrSpace.hair)) {
                    this@LiveComment.CommentContent(comment, appearance.foreground, author, actions.gifHeart)
                }

                if (veil == null) this@LiveComment.CommentFeedback(comment, appearance.foreground, actions, menu)
            }
        }
    }
}

/** The summary moves below the actions when a narrow reply has no room for both. */
@Composable
private fun NrAppearance.CommentFeedback(comment: ThreadComment, foreground: Color, actions: CommentActions,
    menu: CommentDialogState) {
    val theme = this
    val target = comment.reactionTarget(actions.onToggleReaction)
    val reactions = actions.onToggleReaction?.let {
        ReactionSlot(
            open = menu.reactionsOpen,
            onOpenChange = { open -> menu.reactionsOpen = open },
            palette = actions.palette,
            target = target,
            onMore = { menu.current = CommentDialogKind.EmojiPicker },
        )
    }

    val openQuickBar = reactions?.let { { menu.reactionsOpen = true } }

    FlowRow(
        itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(NrSize.touch - ActionHeight),
        modifier = Modifier.fillMaxWidth().padding(top = NrSpace.hair),
    ) {
        theme.CommentActionRow(
            spec = CommentActionRowSpec(comment, foreground, actions.onVote, actions.onReply, reactions,
                likeBursts = menu.likeBursts),
        )

        CommentReactionSummary(target.reactions, foreground, actions.onShowReactions ?: openQuickBar,
            Modifier.offset(x = ActionPadding))
    }
}

@Composable
private fun NrAppearance.PressableRow(
    appearance: CommentAppearance,
    gestures: CommentGestures,
    onArrivalFinish: (() -> Unit)?,
    content: @Composable RowScope.() -> Unit,
) {
    val theme = this

    var pressed by remember { mutableStateOf(false) }
    val motion = theme.motion
    val scale by animateFloatAsState(
        targetValue = if (pressed) PRESSED_SCALE else 1f,
        animationSpec = motion.controlSpring(),
        label = "commentPressScale",
    )

    val highlightAlpha by animateFloatAsState(
        targetValue = if (pressed) PRESSED_HIGHLIGHT_ALPHA else 0f,
        animationSpec = motion.effect(PRESS_HIGHLIGHT_MILLIS),
        label = "commentPressBg",
    )

    val entrance = rememberEntrance(arriving = onArrivalFinish != null, owner = theme)
    val arrival = theme.rememberArrivalFlash(onArrivalFinish)
    val accent = MaterialTheme.colorScheme.primary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(arrival.modifier)
            .graphicsLayer { applyEntrance(scale, entrance.value) }
            .drawBehind {
                drawRect(accent.copy(alpha = ARRIVAL_HIGHLIGHT_ALPHA * arrival.level))
                drawRect(appearance.foreground.copy(alpha = highlightAlpha))
            }
            .commentGestures(gestures) { pressed = it }
            .padding(start = appearance.contentInset, end = appearance.contentInset, top = NrSpace.md,
                bottom = NrSpace.xs),
        content = content,
    )
}

@Composable
private fun NrAppearance.CommentContent(comment: ThreadComment, foreground: Color, gestures: AuthorGestures,
    gifHeart: GifHeart?) {
    Column {
        if (comment.body.isNotBlank()) {
            MentionText(
                text = MentionedText(comment.body, comment.mentions),
                style = MentionStyle(MaterialTheme.typography.commentBody.copy(
                    color = foreground.copy(alpha = BODY_TEXT_ALPHA),
                )),
                gestures = MentionGestures(gestures.onOpenUser, gestures.onLongPress),
            )
        }

        comment.gif?.let { gif ->
            Spacer(Modifier.height(NrSpace.sm))
            CommentGif(gif, owner = this@CommentContent, heart = gifHeart)
        }
    }
}

private fun GraphicsLayerScope.applyEntrance(scale: Float, entrance: Float) {
    scaleX = scale
    scaleY = scale
    alpha = entrance
    translationY = (1f - entrance) * EntranceOffset.toPx()
}
