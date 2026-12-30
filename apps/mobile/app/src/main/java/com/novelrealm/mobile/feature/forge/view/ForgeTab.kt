package com.novelrealm.mobile.feature.forge.view

/** The five tools of La Forge. */
internal enum class ForgeTab { STYLE, GROUND, TEXT, SIGNATURE, FORMAT }

internal enum class StylePage { SENTENCE, MINE }

internal enum class GroundPage { PICTURE, EFFECT, COLOR, MATTER, FRAME }

/** On a page that is for [words], a finger takes the words of the card and not the whole text. */
internal enum class TextPage(val words: Boolean = false) {
    VOICE, COLOR, SIZE, MARK(true), DECOR, PHRASE(true)
}

/** What a finger can hold on the card. */
internal enum class CardPiece { TEXT, SIGNATURE, PICTURE }
