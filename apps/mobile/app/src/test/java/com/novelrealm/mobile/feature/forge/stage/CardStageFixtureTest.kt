package com.novelrealm.mobile.feature.forge.stage

import android.graphics.Typeface
import androidx.compose.ui.graphics.ImageBitmap
import com.novelrealm.mobile.core.carddraw.press.CardFonts
import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.press.CardSubject
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import com.novelrealm.mobile.feature.forge.press.PressedCard

private object SystemFonts : CardFonts {
    override val relic: Typeface = Typeface.DEFAULT
    override val seal: Typeface = Typeface.DEFAULT
    override val page: Typeface = Typeface.DEFAULT

    override fun face(voice: CardVoice, weight: Int, italic: Boolean): Typeface = Typeface.DEFAULT

    override fun sample(voice: CardVoice): Typeface = Typeface.DEFAULT

    override fun voices(text: String) = CardVoice.entries

    override fun resolve(voice: CardVoice, text: String): CardVoice = voice
}

internal fun pressedCard(sentence: String, recipe: CardRecipe = CardRecipe(), mode: CardMode = CardMode.FULL):
    PressedCard {
    val gray = 0xFF808080.toInt()
    val palette = CardPalette(gray, gray, gray, gray, gray, 0xFFFFFFFF.toInt(), 0xFF000000.toInt())
    val pictures = CardPictures(null, palette, SystemFonts)
    val sheet = CardPress.compose(recipe, CardSubject(sentence, "Dracula", "Chapter 3"), pictures, mode)

    return PressedCard(recipe, sheet, pictures, ImageBitmap(1, 1))
}
