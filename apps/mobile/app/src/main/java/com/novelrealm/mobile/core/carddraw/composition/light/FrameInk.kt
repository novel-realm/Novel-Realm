package com.novelrealm.mobile.core.carddraw.composition.light

import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.press.CardColors
import com.novelrealm.mobile.core.data.card.recipe.CardFrame
import com.novelrealm.mobile.core.designsystem.tonal.contrastRatio
import com.novelrealm.mobile.core.designsystem.tonal.luminanceOf

private const val SIDE = 20f
private const val VISIBLE = 1.6

/** The colours of the card once its veil lies on the picture: a frame that finds its own ink stays visible there. */
internal fun LetterInk.settled(light: LightMap): CardColors {
    val drawn = layer.room.look.frame in listOf(CardFrame.LINE, CardFrame.ENGRAVED)

    if (!over || !drawn || layer.tone.frame != null) return colors

    val around = light.around(layer.frame)
    val pale = contrastRatio(around, luminanceOf(PALE_FRAME)) > VISIBLE

    return if (pale) colors else colors.copy(frame = layer.tone.contrastInk(around))
}

private fun LightMap.around(frame: CardBox): Double {
    val sides = listOf(
        frame.copy(bottom = frame.top + SIDE),
        frame.copy(top = frame.bottom - SIDE),
        frame.copy(right = frame.left + SIDE),
        frame.copy(left = frame.right - SIDE),
    )

    return sides.sumOf { under(it).middle } / sides.size
}
