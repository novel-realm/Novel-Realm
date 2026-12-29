package com.novelrealm.mobile.core.ui.comment.actions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddReaction
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.gesture.compactTouchTarget
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.social.NrActionPlacement.Reply
import com.novelrealm.mobile.core.designsystem.social.NrHeart
import com.novelrealm.mobile.core.designsystem.social.NrHeartSpec
import com.novelrealm.mobile.core.designsystem.social.NrSocialAction
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.ui.comment.reaction.ReactionSlot
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.emoji.reaction.QuickReactionPopup

/** The visual height of the row; each target still measures [NrSize.touch]. */
internal val ActionHeight = NrSocialGeometry.compactAction

/** The horizontal padding of an action, by which the row is pulled left so the first glyph sits on the text column. */
internal val ActionPadding = NrSpace.md

/** What the action row of one message shows and does; a null action is not offered. */
internal data class CommentActionRowSpec(
    val comment: ThreadComment,
    val foreground: Color,
    val onVote: ((value: Int) -> Unit)?,
    val onReply: (() -> Unit)?,
    val reactions: ReactionSlot? = null,
    val likeBursts: Int = 0,
)

/**
 * The actions of a message, in a compact row under its text, as YouTube, Threads and Bluesky lay them out: like and
 * its count, dislike, reply, react. Icons only, grouped on the left so the eye does not cross the screen, each glyph
 * 18 dp in a 48 dp target.
 */
@Composable
internal fun NrAppearance.CommentActionRow(spec: CommentActionRowSpec, modifier: Modifier = Modifier) {
    val appearance = this
    val ink = ActionInk(spec.foreground, MaterialTheme.colorScheme.primary)

    FlowRow(
        itemVerticalAlignment = Alignment.CenterVertically,
        verticalArrangement = Arrangement.spacedBy(NrSize.touch - ActionHeight),
        modifier = modifier.offset(x = -ActionPadding),
    ) {
        appearance.VoteButton(VoteDirection.Up, spec)
        appearance.VoteButton(VoteDirection.Down, spec)
        spec.onReply?.let { reply ->
            IconAction(Icons.Outlined.ChatBubbleOutline, stringResource(R.string.ui_comment_reply_label),
                ink.idle, reply)
        }

        spec.reactions?.let { slot -> ReactAction(slot, ink.idle) }
    }
}

@Composable
internal fun ReplyActionRow(spec: CommentActionRowSpec, onShowLikes: ((Long, Long) -> Unit)?) {
    val comment = spec.comment
    val heart = NrHeartSpec(comment.myVote == LIKE, comment.likeCount, spec.likeBursts)

    FlowRow(Modifier.padding(top = NrSpace.hair).offset(x = -ActionPadding),
        itemVerticalAlignment = Alignment.CenterVertically,
        verticalArrangement = Arrangement.spacedBy(NrSize.touch - ActionHeight)) {
        spec.onReply?.let { reply ->
            Reply.NrSocialAction(Icons.Outlined.ChatBubbleOutline, stringResource(R.string.ui_comment_reply_label),
                0, reply)
        }

        Reply.NrHeart(heart, spec.onVote?.let { vote -> { vote(LIKE) } },
            onShowLikes?.let { show -> { show(comment.id, comment.likeCount) } })
    }
}

/** The « Réagir » button, and the quick strip it floats above itself, over the thread rather than in its flow. */
@Composable
private fun ReactAction(slot: ReactionSlot, tint: Color) {
    Box {
        IconAction(Icons.Outlined.AddReaction, stringResource(R.string.ui_comment_react_label),
            tint) { slot.onOpenChange(!slot.open) }

        if (slot.open) QuickReactionPopup(slot.request(), slot.palette)
    }
}

@Composable
private fun IconAction(icon: ImageVector, description: String, tint: Color, onClick: () -> Unit) {
    CompactAction(onClick = onClick) {
        NrIcon(NrIconSpec(icon, description), Modifier.size(NrSize.iconCompact), tint = tint)
    }
}

/**
 * One action of the row: a pill [ActionHeight] high, its ripple drawn on the pill only, while the touch target around
 * it keeps 48 dp. A null [onClick] shows the action without letting it be pressed.
 */
@Composable
internal fun CompactAction(
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .compactTouchTarget(ActionHeight)
            .clickable(source, indication = null, enabled = onClick != null, role = Role.Button) {
                onClick?.invoke()
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .height(ActionHeight)
                .widthIn(min = NrSize.touch)
                .clip(NrShape.pill)
                .indication(source, ripple())
                .padding(horizontal = ActionPadding),
            content = content,
        )
    }
}
