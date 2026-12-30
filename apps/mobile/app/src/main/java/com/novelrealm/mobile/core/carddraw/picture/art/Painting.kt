package com.novelrealm.mobile.core.carddraw.picture.art

import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.data.card.recipe.CardPlace

/** The gallery in display order. Recipes refer to [id], never the translated title or position in the gallery. */
enum class Painting(val id: String, val artist: String, val place: CardPlace, val palette: CardPalette) {
    NORTH_CAPE("north-cape", "Balke", CardPlace.MIDDLE, CardPalette(
        0xFF696043.toInt(), 0xFFB4A788.toInt(), 0xFF181611.toInt(), 0xFF3C382A.toInt(),
        0xFFF1EFE9.toInt(), 0xFFFBF8F2.toInt(), 0xFF23211B.toInt(),
    )),
    THE_GUST("the-gust", "van de Velde", CardPlace.TOP, CardPalette(
        0xFF887E5E.toInt(), 0xFFCFCAB0.toInt(), 0xFF171611.toInt(), 0xFF3A372C.toInt(),
        0xFFF2F0E9.toInt(), 0xFFFBF8F2.toInt(), 0xFF22201B.toInt(),
    )),
    EVENING_TWILIGHT("evening-twilight", "Church", CardPlace.BOTTOM, CardPalette(
        0xFFA56340.toInt(), 0xFFC37989.toInt(), 0xFF1C120D.toInt(), 0xFF452D21.toInt(),
        0xFFF4E6E9.toInt(), 0xFFFBF5F2.toInt(), 0xFF271C17.toInt(),
    )),
    ISLAND_OF_THE_DEAD("island-of-the-dead", "Böcklin", CardPlace.TOP, CardPalette(
        0xFF7C3B1D.toInt(), 0xFFE7A356.toInt(), 0xFF1F110A.toInt(), 0xFF4C2A1A.toInt(),
        0xFFF5EEE5.toInt(), 0xFFFBF4F2.toInt(), 0xFF2A1A13.toInt(),
    )),
    VESUVIUS("vesuvius", "Dahl", CardPlace.BOTTOM, CardPalette(
        0xFF7C2F1D.toInt(), 0xFFB49F88.toInt(), 0xFF1F0E0A.toInt(), 0xFF4D2319.toInt(),
        0xFFF1EDE9.toInt(), 0xFFFBF3F2.toInt(), 0xFF2A1813.toInt(),
    )),
    HALFWAY_ROCK("halfway-rock", "Lane", CardPlace.TOP, CardPalette(
        0xFF8A6E50.toInt(), 0xFFE7CA98.toInt(), 0xFF191510.toInt(), 0xFF3E3328.toInt(),
        0xFFF5EFE5.toInt(), 0xFFFBF6F2.toInt(), 0xFF231F1A.toInt(),
    ));

    val asset: String get() = "cards/paintings/$id.webp"

    companion object {
        /** An unknown painting follows the same rule as a missing cover, including on a second device. */
        fun resolve(id: String?, novelId: Long): Painting =
            entries.find { it.id == id } ?: entries[novelId.mod(entries.size)]
    }
}
