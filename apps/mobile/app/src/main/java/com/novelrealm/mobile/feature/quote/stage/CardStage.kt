package com.novelrealm.mobile.feature.quote.stage

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import com.novelrealm.mobile.core.data.carddesign.toWire
import com.novelrealm.mobile.core.data.cardprint.arrangement.SceneLayer
import com.novelrealm.mobile.core.data.cardprint.artwork.CardFraming
import com.novelrealm.mobile.core.data.cardprint.printing.CardPainter
import com.novelrealm.mobile.core.data.cardprint.printing.CardScene
import com.novelrealm.mobile.core.data.quotecard.CardRatio
import com.novelrealm.mobile.core.designsystem.elevation.NrElevation
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.ui.attachment.quote.cardRatio
import com.novelrealm.mobile.feature.quote.arrangement.ArrangeStage
import com.novelrealm.mobile.feature.quote.forge.ForgeAction
import com.novelrealm.mobile.feature.quote.forge.ForgeTool
import com.novelrealm.mobile.feature.quote.forge.ForgeUiState
import com.novelrealm.mobile.feature.quote.rewrite.RewriteStage

private val DOT = NrSpace.xs + NrSpace.hair
private const val FAINT_DOT = 0.38f
private const val OUTLINE_ALPHA = 0.4f

/** The state, the appearance and the way back of the stage, gathered to keep its composables short. */
internal data class StageContext(val state: ForgeUiState, val appearance: NrAppearance,
    val onAction: (ForgeAction) -> Unit)

/**
 * The card, as large as the stage lets it be at its ratio, with its page dots beside it and its chip on its edge.
 * The open tool decides what a finger does on it: turn templates, frame the picture, open the rewrite, trim and mark
 * the text, or move its blocks of text; while the keyboard is up, the words are written on the card itself. A
 * hairline marks its edge on screen only, so that a night card still stands out of the dark room.
 */
@Composable
internal fun CardStage(context: StageContext, modifier: Modifier = Modifier) {
    val state = context.state
    val ratio = state.card?.ratio ?: CardRatio.PORTRAIT
    val aspect by animateFloatAsState(ratio.aspect, context.appearance.motion.sheetSpring(), label = "ratio")
    val back = roomTap(state)
    val room = if (back == null) Modifier else Modifier.pointerInput(back) {
        detectTapGestures { context.onAction(back) }
    }

    BoxWithConstraints(modifier.then(room), contentAlignment = Alignment.Center) {
        val size = fitted(aspect, maxWidth, maxHeight)

        Box(Modifier.size(size)) {
            Box(Modifier.fillMaxSize().shadow(NrElevation.modal, NrShape.medium).clip(NrShape.medium)
                .border(NrLayout.hairline, context.appearance.colors.outline, NrShape.medium)) {
                when {
                    state.rewriting -> RewriteStage(context)
                    state.tool == ForgeTool.FOND -> FramingStage(context)
                    state.tool == ForgeTool.TEXTE && state.trimming -> TextStage(context)
                    state.tool == ForgeTool.TEXTE -> LetterStage(context)
                    state.tool == ForgeTool.DISPOSITION -> ArrangeStage(context)
                    else -> StagePager(context)
                }
            }

            StageChip(context, Modifier.align(Alignment.BottomCenter).padding(bottom = NrSpace.sm))

            if (state.pages > 1) PageDots(state.page, state.pages, context.appearance,
                Modifier.align(Alignment.CenterEnd).offset(x = DOT + NrSpace.sm))
        }
    }
}

/** A tap on the room around the card steps back as Back does: out of the writing, then the excerpt, then the tool. */
private fun roomTap(state: ForgeUiState): ForgeAction? = when {
    state.rewriting -> ForgeAction.Rewrite(false)
    state.trimming -> ForgeAction.Excerpt(false)
    state.tool != null -> ForgeAction.Tool(null)
    else -> null
}

/** A scene drawn at the size of its box, the [framing] or the block [moving] under a finger in place of its own. */
@Composable
internal fun SceneCanvas(scene: CardScene, modifier: Modifier = Modifier, framing: CardFraming? = null,
    moving: SceneLayer? = null) {
    val painter = remember { CardPainter() }

    Canvas(modifier.fillMaxSize()) {
        val ratio = size.width / scene.width

        scale(ratio, pivot = Offset.Zero) {
            drawIntoCanvas { painter.draw(it.nativeCanvas, scene, framing, moving) }
        }
    }
}

/** The current scene, cross-fading from the previous one when the card changes. */
@Composable
internal fun FadingScene(context: StageContext, modifier: Modifier = Modifier, framing: CardFraming? = null) {
    val scene = context.state.scenes.current?.scene ?: return

    Crossfade(scene, modifier, context.appearance.motion.effect(), label = "scene") { shown ->
        SceneCanvas(shown, framing = framing)
    }
}

/** The outline of the area the picture fills, while the background tool is open. */
@Composable
internal fun PictureOutline(scene: CardScene, appearance: NrAppearance, modifier: Modifier = Modifier) {
    val area = scene.backdrop.pictureArea ?: return
    val ink = appearance.colors.ink.copy(alpha = OUTLINE_ALPHA)

    Canvas(modifier.fillMaxSize()) {
        val ratio = size.width / scene.width

        drawRect(ink, Offset(area.left * ratio, area.top * ratio),
            Size(area.width() * ratio, area.height() * ratio),
            style = Stroke(NrLayout.hairline.toPx()))
    }
}

@Composable
private fun PageDots(page: Int, pages: Int, appearance: NrAppearance, modifier: Modifier = Modifier) {
    val colors = appearance.colors

    Column(modifier, Arrangement.spacedBy(NrSpace.sm)) {
        repeat(pages) { index ->
            val color = if (index == page) colors.ink else colors.inkMuted.copy(alpha = FAINT_DOT)

            Box(Modifier.size(DOT).background(color, NrShape.circle))
        }
    }
}

/** The largest box of [aspect] (width over height) that fits in the room. */
private fun fitted(aspect: Float, maxWidth: Dp, maxHeight: Dp): DpSize =
    if (maxWidth / maxHeight > aspect) DpSize(maxHeight * aspect, maxHeight) else DpSize(maxWidth, maxWidth / aspect)

/** Width over height of the card at this ratio. */
internal val CardRatio.aspect: Float get() = cardRatio(toWire())
