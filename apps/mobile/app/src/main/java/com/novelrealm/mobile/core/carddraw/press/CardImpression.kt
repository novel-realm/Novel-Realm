package com.novelrealm.mobile.core.carddraw.press

import android.graphics.Canvas
import androidx.core.graphics.withScale
import com.novelrealm.mobile.core.carddraw.type.setting.Lettering
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.data.card.recipe.CardRange

enum class CardPart { WHOLE, GROUND, WORDS, SIGNATURE }

data class PlacedWord(val text: String, val range: CardRange, val box: CardBox)

data class CardColors(
    val ground: Int,
    val ink: Int,
    val accent: Int,
    val mark: Int,
    val line: Int,
    val frame: Int,
)

/** All distances are measured on a card of width [CardPress.WIDTH], including the boxes used for gestures. */
class CardSheet internal constructor(
    text: Lettering,
    val signatureBox: CardBox?,
    val colors: CardColors,
    val place: CardPlace,
    private val render: (Canvas, CardPart) -> Unit,
) {
    val textBox = text.bounds

    /** The drop cap, drawn apart from the rest of the first word. */
    val initialBox = text.initial
    val size = text.size
    val lines = text.lines.size
    val words = text.lines.flatMap { it.targets() }

    fun draw(canvas: Canvas, part: CardPart = CardPart.WHOLE) {
        val scale = canvas.width / CardPress.WIDTH

        canvas.withScale(scale, scale) { render(this, part) }
    }
}
