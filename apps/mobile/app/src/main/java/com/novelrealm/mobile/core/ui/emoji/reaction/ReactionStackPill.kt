package com.novelrealm.mobile.core.ui.emoji.reaction

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.zIndex
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.count.NrRollingCount
import com.novelrealm.mobile.core.designsystem.spacing.NrEmojiGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.NrEmojiType
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionCount

private const val STACK_SIZE = 3
private const val COUNT_ALPHA = 0.45f
private val StackOverlap = -NrEmojiGeometry.overlap

@Composable
@ReadOnlyComposable
private fun reactionDiameter() = with(LocalDensity.current) {
    maxOf(NrSpace.xl, NrEmojiType.stack.lineHeight.toDp() + NrSpace.xs)
}

/** The look of a stack: the ink of the reader's page and its paper, on which the stacked emoji are cut out. */
@Immutable
data class StackStyle(val ink: Color, val paper: Color)

/**
 * The reactions of a paragraph as a footnote, as WhatsApp and Messenger summarise them: the three most put emoji
 * stacked, then the total, in the reader's colour when the reader reacted. A tap opens the quick bar on the pill.
 */
@Composable
fun ReactionStackPill(reactions: List<ReactionCount>, style: StackStyle, onOpen: (ReactionAnchor) -> Unit,
    modifier: Modifier = Modifier) {
    if (reactions.isEmpty()) return

    val coordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .heightIn(min = NrSize.touch)
            .onGloballyPositioned { coordinates.value = it }
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.ui_comment_react_label)) {
                coordinates.value?.let { onOpen(it.toReactionAnchor()) }
            }
            .padding(horizontal = NrSpace.sm),
    ) {
        EmojiStack(topReactions(reactions), style.paper)
        ReactionTotal(reactions, style.ink)
    }
}

/** The total that follows the emoji: in the reader's colour when the reader reacted, else in a pale [ink]. */
@Composable
internal fun ReactionTotal(reactions: List<ReactionCount>, ink: Color, alpha: Float = COUNT_ALPHA) {
    val mine = reactions.any { it.mine }
    val style = MaterialTheme.typography.labelMedium.copy(
        color = if (mine) MaterialTheme.colorScheme.primary else ink.copy(alpha = alpha),
        fontWeight = if (mine) FontWeight.SemiBold else FontWeight.Medium,
    )

    NrRollingCount(reactions.sumOf { it.count }, style, Modifier.padding(start = NrSpace.xs))
}

/** The most put emoji first, at most three: the summary Facebook, Messenger and WhatsApp show. */
fun topReactions(reactions: List<ReactionCount>): List<ReactionCount> =
    reactions.sortedByDescending { it.count }.take(STACK_SIZE)

/**
 * [reactions] stacked, the first on top, each overlapping the next. Over a known [paper] each emoji sits on a disc of
 * it; with an unspecified one, the ring around each emoji is cut out of the one below, whatever lies behind.
 */
@Composable
fun EmojiStack(reactions: List<ReactionCount>, paper: Color, modifier: Modifier = Modifier) {
    val cutOut = paper == Color.Unspecified
    val diameter = reactionDiameter()

    Row(
        horizontalArrangement = Arrangement.spacedBy(StackOverlap),
        modifier = if (cutOut) modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        else modifier,
    ) {
        reactions.forEachIndexed { index, reaction ->
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .zIndex((STACK_SIZE - index).toFloat())
                    .sizeIn(minWidth = diameter, minHeight = diameter)
                    .then(if (cutOut) Modifier.cutOutBelow() else Modifier.background(paper, CircleShape)),
            ) {
                NrText(NrTextRole.Inherit, reaction.emoji, options = NrTextOptions(style = NrEmojiType.stack))
            }
        }
    }
}

/** Clears a disc behind the emoji before drawing it, so that it stands out of the one it overlaps. */
private fun Modifier.cutOutBelow(): Modifier = drawWithContent {
    drawCircle(NrPigment.black, radius = size.minDimension / 2, blendMode = BlendMode.Clear)
    drawContent()
}
