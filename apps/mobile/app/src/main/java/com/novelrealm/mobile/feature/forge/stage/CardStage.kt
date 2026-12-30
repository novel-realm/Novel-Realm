package com.novelrealm.mobile.feature.forge.stage

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardPart
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.designsystem.bounding.NrBounding
import com.novelrealm.mobile.core.designsystem.bounding.nrBounding
import com.novelrealm.mobile.core.designsystem.bounding.nrCentreGuide
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.press.LiftedCard
import com.novelrealm.mobile.feature.forge.view.CardPiece
import com.novelrealm.mobile.feature.forge.words.WordTargets
import kotlin.math.roundToInt

private const val FAINT = 0.35f
private const val SMALLER = 0.985f

/**
 * The card on the screen, with the ring of what is held. The picture is drawn off the main thread: here it is only
 * laid where the card stands, in two layers while a finger moves one of them.
 */
@Composable
internal fun CardStage(controls: ForgeUiState, room: StageRoom, onAction: (ForgeAction) -> Unit,
    modifier: Modifier = Modifier) {
    val state = controls.live?.invoke() ?: controls
    val recipe = state.recipe ?: return
    val motion = materialAppearance().motion
    val pose = StagePose(recipe.ratio, state.view.alone)
    val frame = rememberStageFrame(room.card(pose.ratio, pose.alone), pose, motion)
    val dressed = rememberDressing(state.stage.card?.recipe?.look, motion)
    val hand = rememberHand(state, onAction) { frame.value }
    val lifted = rememberLifted(state, hand)

    Box(modifier.fillMaxSize().stageTouches(hand).nrBounding { state.bounding(hand, frame.value) }) {
        Box(Modifier.standing(frame).graphicsLayer {
            alpha = FAINT + (1f - FAINT) * dressed.value
            scaleX = SMALLER + (1f - SMALLER) * dressed.value
            scaleY = scaleX
            shape = NrShape.editorPreview
            clip = true
        }.nrCentreGuide { hand.drag?.guided == true }.drawBehind {
            state.stage.image?.let { lay(it, hand.drag, lifted.value) }
        }.stageSemantics(state, onAction)) {
            if (state.view.byWord) WordTargets(state, onAction)
        }
    }
}

@Composable
private fun rememberHand(state: ForgeUiState, onAction: (ForgeAction) -> Unit, frame: () -> Rect): StageHand {
    val haptics = rememberNrHaptics()
    val density = LocalDensity.current
    val now = rememberUpdatedState(state)
    val act = rememberUpdatedState(onAction)
    val place = rememberUpdatedState(frame)
    val hand = remember(haptics, density) {
        StageHand({ now.value.scene(place.value()) }, { act.value(it) }, PhoneFeel(haptics, density))
    }

    SideEffect(state.stage.card, hand) { state.stage.card?.let(hand::drawn) }

    return hand
}

/** The two layers of the card, made as soon as a finger lands on a piece that it may move. */
@Composable
private fun rememberLifted(state: ForgeUiState, hand: StageHand): State<LiftedCard?> {
    val piece = hand.held

    return produceState<LiftedCard?>(null, piece) {
        value = null

        val card = state.stage.card
        val part = if (piece == CardPiece.SIGNATURE) CardPart.SIGNATURE else CardPart.WORDS

        if (piece != null && card != null) value = state.tiles.lift(card, part)
    }
}

private fun ForgeUiState.scene(frame: Rect): StageScene? = stage.card?.let { StageScene(it, frame, view) }

/** The ring: around the words or the signature, wherever a finger has taken them, or inside the whole picture. */
private fun ForgeUiState.bounding(hand: StageHand, frame: Rect): NrBounding? {
    val sheet = stage.card?.sheet
    val shift = hand.drag?.takeIf { it.piece == view.held }?.shift ?: Offset.Zero

    fun around(box: CardBox): Rect = frame.onScreen(box).translate(shift * frame.unit)

    return when (view.held.takeIf { sheet != null }) {
        CardPiece.TEXT -> sheet?.let { NrBounding(around(it.textBox), sizable = true) }
        CardPiece.SIGNATURE -> sheet?.signatureBox?.let { NrBounding(around(it)) }
        CardPiece.PICTURE -> NrBounding(frame, inside = true)
        null -> null
    }
}

/** Gives the content the place and the size of [frame], read while laying out so that a motion composes nothing. */
private fun Modifier.standing(frame: State<Rect>): Modifier = layout { measurable, constraints ->
    val rect = frame.value
    val placed = measurable.measure(Constraints.fixed(rect.width.roundToInt(), rect.height.roundToInt()))

    layout(constraints.maxWidth, constraints.maxHeight) {
        placed.place(rect.left.roundToInt(), rect.top.roundToInt())
    }
}

private fun DrawScope.lay(card: ImageBitmap, drag: StageDrag?, layers: LiftedCard?) {
    if (drag == null || !drag.moving || layers == null) return lay(card)

    val shift = drag.shift * (size.width / CardPress.WIDTH)

    lay(layers.rest)
    translate(shift.x, shift.y) { lay(layers.part) }
}

/** An image as wide as the card, whose shape may still be that of the one before. */
private fun DrawScope.lay(image: ImageBitmap) {
    val height = size.width * image.height / image.width

    drawImage(image, dstSize = IntSize(size.width.roundToInt(), height.roundToInt()),
        filterQuality = FilterQuality.Medium)
}
