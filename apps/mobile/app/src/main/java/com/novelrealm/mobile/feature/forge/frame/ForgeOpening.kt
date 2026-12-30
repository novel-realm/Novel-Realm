package com.novelrealm.mobile.feature.forge.frame

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.novelrealm.mobile.core.designsystem.editor.NrEditorGeometry
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrReadingGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Curve
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

/** The time the editor takes to come out of the page, which stays in sight under it meanwhile. */
internal const val FORGE_OPENS = 380
private const val CLOSES = 260

/** The share of the way at which the tools start to come, and the one by which the card is there. */
private const val TOOLS = 0.3f
private const val CARD = 0.2f

/** How far the editor has come out of the page it was opened from, from 0 to 1; [Open] when it slid in as a screen. */
@Immutable
internal class ForgeOpening(val shown: () -> Float) {
    val tools: () -> Float = { ((shown() - TOOLS) / (1 - TOOLS)).coerceIn(0f, 1f) }

    companion object {
        val Open = ForgeOpening { 1f }
    }
}

/** Takes a card that stands at [place] in this layer from the small one of the page to there. */
internal fun Modifier.growing(opening: ForgeOpening, place: () -> Rect): Modifier = graphicsLayer {
    val way = opening.shown()

    if (way < 1f) {
        val card = place()
        val scale = lerp(NrReadingGeometry.quoteCover.toPx(), card.width, way) / card.width

        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = scale
        scaleY = scale
        translationX = lerp(NrSpace.xxl.toPx(), card.left, way) - card.left * scale
        translationY = lerp(size.height - NrEditorGeometry.openingFoot.toPx(), card.top, way) - card.top * scale
        alpha = (way / CARD).coerceAtMost(1f)
        shape = CardCorners(card, lerp(NrEditorGeometry.openingCorner.toPx(), corner(card), way))
        clip = true
    }
}

/** The [card] alone in a layer larger than itself, its corners as round as [radius]. */
private class CardCorners(private val card: Rect, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(card, CornerRadius(radius)))
}

private fun Density.corner(card: Rect): Float = NrShape.editorPreview.topStart.toPx(card.size, this)

internal fun Modifier.rising(opening: ForgeOpening): Modifier = graphicsLayer {
    translationY = NrEditorGeometry.toolRise.toPx() * (1 - opening.tools())
}

/** The opening of an editor that [grows] out of the page under it, along the transition of its entry, back included. */
@Composable
internal fun rememberOpening(grows: Boolean): ForgeOpening {
    if (!grows || !materialAppearance().motion.decorated) return ForgeOpening.Open

    val way = LocalNavAnimatedContentScope.current.transition.animateFloat({
        tween(if (targetState == EnterExitState.Visible) FORGE_OPENS else CLOSES, easing = Curve.standard)
    }, label = "opening") { if (it == EnterExitState.Visible) 1f else 0f }

    return remember(way) { ForgeOpening { way.value } }
}
