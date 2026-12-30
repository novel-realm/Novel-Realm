package com.novelrealm.mobile.feature.forge.tile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.novelrealm.mobile.core.carddraw.decor.SealRed
import com.novelrealm.mobile.core.carddraw.press.CardContrast.darkGround
import com.novelrealm.mobile.core.data.card.recipe.CardSignature
import com.novelrealm.mobile.core.designsystem.color.NrPigment

/** The grid a scheme is drawn on, whatever the size of its tile. */
private const val WIDTH = 64f
private const val WORDS = 0.34f
private const val STRONG = 1f
private const val SOFT = 0.7f
private const val CORNER = 1.5f
private val SENTENCE = listOf(Rect(9f, 22f, 55f, 26f), Rect(9f, 30f, 49f, 34f), Rect(9f, 38f, 37f, 42f))

/** Where a signature puts the title and the chapter, and its seal. */
private data class Scheme(val title: Rect, val chapter: Rect, val seal: Rect? = null)

private val CardSignature.scheme: Scheme? get() = when (this) {
    CardSignature.LEFT -> Scheme(Rect(9f, 63f, 33f, 67f), Rect(9f, 70f, 25f, 73f))
    CardSignature.CENTER -> Scheme(Rect(20f, 63f, 44f, 67f), Rect(24f, 70f, 40f, 73f))
    CardSignature.ENDS -> Scheme(Rect(9f, 69f, 27f, 73f), Rect(41f, 69f, 55f, 73f))
    CardSignature.UNDER -> Scheme(Rect(9f, 48f, 33f, 52f), Rect(9f, 55f, 25f, 58f))
    CardSignature.SEAL -> Scheme(Rect(9f, 63f, 27f, 67f), Rect(9f, 70f, 21f, 73f), Rect(43f, 59f, 57f, 73f))
    CardSignature.NONE -> null
}

/** A small plan of the card on its [ground]: its sentence in three strokes, and the place of the signature. */
@Composable
internal fun SignatureScheme(signature: CardSignature, ground: Int, modifier: Modifier = Modifier) {
    val ink = if (darkGround(ground)) NrPigment.white else NrPigment.lightInk

    Canvas(modifier.fillMaxSize()) {
        drawRect(NrPigment.argb(ground))

        SENTENCE.forEach { line ->
            val centred = signature == CardSignature.CENTER

            stroke(if (centred) line.translate((WIDTH - line.width) / 2 - line.left, 0f) else line, ink, WORDS)
        }

        signature.scheme?.let { scheme ->
            stroke(scheme.title, ink, STRONG)
            stroke(scheme.chapter, ink, SOFT)
            scheme.seal?.let { stroke(it, NrPigment.argb(SealRed), STRONG) }
        }
    }
}

private fun DrawScope.stroke(box: Rect, color: Color, alpha: Float) {
    val unit = size.width / WIDTH

    drawRoundRect(color, Offset(box.left, box.top) * unit, Size(box.width, box.height) * unit,
        CornerRadius(CORNER * unit), alpha = alpha)
}
