package com.novelrealm.mobile.core.ui.comment.reaction

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.comment.actions.CompactAction
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionCount
import com.novelrealm.mobile.core.ui.emoji.reaction.EmojiStack
import com.novelrealm.mobile.core.ui.emoji.reaction.ReactionTotal
import com.novelrealm.mobile.core.ui.emoji.reaction.topReactions

private const val COUNT_ALPHA = 0.6f

/**
 * The reactions of a message summed up at the trailing end of its action row, as Facebook and LinkedIn show those of
 * a comment: the three most put emoji stacked, then the total, in the accent when the reader is among them. It has the
 * height of the row's actions, so that the row neither grows nor moves when the first reaction comes.
 */
@Composable
internal fun CommentReactionSummary(reactions: List<ReactionCount>, ink: Color, onClick: (() -> Unit)?,
    modifier: Modifier = Modifier) {
    if (reactions.isEmpty()) return

    val total = reactions.sumOf { it.count }
    val label = UiText.Plural(R.plurals.ui_comment_reactions_count, total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        listOf(total)).resolve()

    CompactAction(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = label },
    ) {
        EmojiStack(topReactions(reactions), Color.Unspecified)
        ReactionTotal(reactions, ink, COUNT_ALPHA)
    }
}
