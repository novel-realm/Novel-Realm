package com.novelrealm.mobile.core.data.card.recipe

import kotlinx.serialization.Serializable

/** A quote card as its author made it: enough to draw it again and to change it, whatever the phone. */
@Serializable
data class CardRecipe(
    val look: CardLook = CardLook(),
    @Serializable(RatioWire::class) val ratio: CardRatio = CardRatio.PORTRAIT,
    val picture: CardPicture = CardPicture(),
    val words: CardText = CardText(),
    val credits: CardCredits = CardCredits(),
    val moved: CardMoves = CardMoves(),
    val schema: Int = SCHEMA,
) {
    companion object {
        const val SCHEMA = 3
        private const val PLAIN_BLUR = 32

        /** The card of a quote its author gave no card: their words on the blurred cover of the novel. */
        val Plain = CardRecipe(CardStyle.GREAT_SKY.look.copy(blur = PLAIN_BLUR))
    }
}

/**
 * [painting] names a picture of the app. [panX] and [panY] place the picture in its frame, from 0 to 100, null while
 * the card frames it by itself; [zoom] adds to it, in percent. [chosen] distinguishes a member's choice from the
 * initial cover or the painting supplied by a style.
 */
@Serializable
data class CardPicture(
    @Serializable(SourceWire::class) val source: PictureSource = PictureSource.COVER,
    val painting: String? = null,
    val panX: Int? = null,
    val panY: Int? = null,
    val zoom: Int = 0,
    val chosen: Boolean = source != PictureSource.COVER,
)

/**
 * [kept] and [marks] count UTF-16 units of the [rewrite] when there is one, else of the passage quoted. [unmarked] says
 * that the member changed the marks, so that the style no longer sets its own.
 */
@Serializable
data class CardText(
    val kept: CardRange? = null,
    val rewrite: String? = null,
    val marks: List<CardMark> = emptyList(),
    val unmarked: Boolean = false,
) {
    companion object {
        const val MAX_LENGTH = 500
        const val MAX_MARKS = 40
    }
}

@Serializable
data class CardRange(val start: Int, val end: Int)

@Serializable
data class CardMark(val start: Int, val end: Int, @Serializable(PenWire::class) val pen: CardPen = CardPen.MARKER)

/** What the signature says, and the [note] written by hand under the words. */
@Serializable
data class CardCredits(
    val title: Boolean = true,
    val chapter: Boolean = true,
    val author: Boolean = false,
    val reader: Boolean = false,
    val note: String = "",
    val chapterTitle: Boolean = false,
) {
    companion object {
        const val MAX_NOTE = 40
    }
}

/** How far a finger moved the words and the signature from where the look puts them, on a card 1080 wide. */
@Serializable
data class CardMoves(val textX: Int = 0, val textY: Int = 0, val creditX: Int = 0, val creditY: Int = 0)
