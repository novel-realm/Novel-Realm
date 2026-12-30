package com.novelrealm.mobile.core.carddraw.press

import android.graphics.Bitmap
import android.graphics.Typeface
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.data.card.recipe.CardVoice

interface CardFonts {
    val relic: Typeface
    val seal: Typeface

    /** The letters of a book at the size of a page, where a sentence is written rather than drawn. */
    val page: Typeface

    fun face(voice: CardVoice, weight: Int, italic: Boolean): Typeface

    /** The letters of [voice] at the size of a label, where its name is written. */
    fun sample(voice: CardVoice): Typeface

    fun voices(text: String): List<CardVoice>

    fun resolve(voice: CardVoice, text: String): CardVoice
}

data class CardPalette(
    val key: Int,
    val second: Int,
    val deep: Int,
    val mid: Int,
    val pale: Int,
    val light: Int,
    val dark: Int,
)

/** The caller owns the software [bitmap]. [bare] is its usable part in fractions of the whole picture. */
data class CardPictures(
    val bitmap: Bitmap?,
    val palette: CardPalette,
    val fonts: CardFonts,
    val novel: CardPalette = palette,
    val bare: CardBox = CardBox(0f, 0f, 1f, 1f),
    val panX: Int = 50,
    val panY: Int = 50,
    val place: CardPlace = CardPlace.AUTO,
) {
    /** The colours of a card on [ground]: those of the picture it shows, or those of its novel. */
    fun colors(ground: CardGround): CardPalette = if (ground.pictured) palette else novel

    fun crop(picture: CardPicture, width: Float, height: Float): CardBox {
        val source = bitmap ?: return CardBox(0f, 0f, width, height)
        val availableWidth = bare.width * source.width
        val availableHeight = bare.height * source.height
        val scale = maxOf(width / availableWidth, height / availableHeight) * (1 + picture.zoom.coerceAtLeast(0) / 100f)
        val visibleWidth = width / scale
        val visibleHeight = height / scale

        val left = bare.left * source.width + (availableWidth - visibleWidth) * (picture.panX ?: panX) / 100f
        val top = bare.top * source.height + (availableHeight - visibleHeight) * (picture.panY ?: panY) / 100f

        return CardBox(left, top, left + visibleWidth, top + visibleHeight)
    }
}
