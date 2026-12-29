package com.novelrealm.mobile.feature.reader.passage.text

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.novelrealm.client.model.BlockActivityResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.count.compactCount
import com.novelrealm.mobile.core.ui.discussion.DiscussionPaperTheme
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionCount
import com.novelrealm.mobile.core.ui.emoji.reaction.ReactionAnchor
import com.novelrealm.mobile.core.ui.emoji.reaction.ReactionStackPill
import com.novelrealm.mobile.core.ui.emoji.reaction.StackStyle
import com.novelrealm.mobile.feature.reader.page.PageDisplay
import com.novelrealm.mobile.feature.reader.style.ReaderStyle

/**
 * The reactions and the comment count of a paragraph, on one line under it at its bottom right, where they sat before
 * the redesign: beside the text they would narrow it, and a commented paragraph would wrap unlike its neighbours.
 */
@Composable
internal fun ParagraphMarks(
    activity: BlockActivityResponse,
    display: PageDisplay,
    onOpenReactions: (ReactionAnchor) -> Unit,
    onOpenThread: () -> Unit,
) {
    val comments = if (display.showInTextComments) activity.commentCount else 0L
    val reacted = display.showInTextReactions && activity.reactions.isNotEmpty()

    if (comments == 0L && !reacted) return

    DiscussionPaperTheme(display.style.foreground, display.style.appearance) {
        Row(Modifier.fillMaxWidth(), Arrangement.End, Alignment.CenterVertically) {
            if (reacted) BlockMarkRow(activity, display.style, onOpenReactions)

            if (comments > 0) PassageMarker(comments, onOpenThread)
        }
    }
}

@Composable
internal fun PassageMarker(count: Long, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val label = pluralStringResource(R.plurals.reader_passage_comment_count, count.toInt(), count)
    val actionLabel = stringResource(R.string.reader_passage_comments_description)
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
        Row(modifier.heightIn(min = NrSize.touch).clip(CircleShape)
            .clickable(role = Role.Button, onClick = onOpen).clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                onClick(actionLabel) { onOpen(); true }
            }.padding(horizontal = NrSpace.sm), verticalAlignment = Alignment.CenterVertically) {
            NrIcon(NrIconSpec(Icons.Outlined.ChatBubbleOutline, size = NrSize.iconMeta))
            Spacer(Modifier.width(NrSpace.xs))
            NrText(NrTextRole.Meta, compactCount(count))
        }
    }
}

/**
 * The reactions of a paragraph as a footnote at its bottom right: the three most put emoji stacked, then the total.
 * A tap opens the quick bar on them, the reactions of the paragraph first.
 */
@Composable
internal fun BlockMarkRow(activity: BlockActivityResponse, style: ReaderStyle, onOpen: (ReactionAnchor) -> Unit,
    modifier: Modifier = Modifier) {
    val reactions = activity.reactions.map { tally ->
        ReactionCount(tally.emoji, tally.count, tally.emoji in activity.myReactions)
    }

    ReactionStackPill(reactions, StackStyle(style.foreground, style.background), onOpen, modifier)
}
