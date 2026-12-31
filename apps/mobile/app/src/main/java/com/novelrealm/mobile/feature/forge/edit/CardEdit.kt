package com.novelrealm.mobile.feature.forge.edit

import com.novelrealm.mobile.core.data.card.dressing.CardLimits
import com.novelrealm.mobile.core.data.card.recipe.CardAlign
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardFrame
import com.novelrealm.mobile.core.data.card.recipe.CardGlow
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMatter
import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardSignature
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.card.recipe.CardVoice

/** What an edit is made against: the [style] the card came from and the last [ground] that showed a picture. */
internal data class CardBase(
    val passage: String,
    val style: CardLook = CardLook(),
    val ground: CardGround = CardGround.COVER,
    val limits: CardLimits = CardLimits(),
)

/** A gesture commits once on release. A [thread] groups successive keystrokes or touches in a picker. */
internal sealed interface CardEdit {
    val thread: String? get() = null
}

/** A change of what a style decides. */
internal sealed interface LookEdit : CardEdit {
    data class Tint(val target: CardTint, val color: CardColor, val fromPicker: Boolean = false) : LookEdit {
        override val thread: String? get() = if (fromPicker) "picker-$target" else null
    }

    data class Level(val target: CardLevel, val value: Float) : LookEdit

    data class Face(val face: CardFace) : LookEdit

    data class Voice(val voice: CardVoice) : LookEdit

    data class Matter(val matter: CardMatter) : LookEdit

    data class Frame(val frame: CardFrame) : LookEdit

    data class Decor(val decor: CardDecor) : LookEdit

    data class Glow(val glow: CardGlow) : LookEdit

    data class Align(val align: CardAlign) : LookEdit

    data class Place(val place: CardPlace) : LookEdit

    data class Signature(val signature: CardSignature) : LookEdit
}

/** A change of what the card says. */
internal sealed interface WordEdit : CardEdit {
    data class Keep(val range: CardRange) : WordEdit

    data class Correct(val text: String) : WordEdit

    data object Restore : WordEdit

    /** A finger over [range] with [pen], null being the eraser. */
    data class Mark(val range: CardRange, val pen: CardPen?) : WordEdit {
        fun drawnOn(words: CardText): Boolean = pen != null && CardMark(range.start, range.end, pen) in words.marks
    }

    data class Credit(val line: CreditLine) : WordEdit

    data class Note(val text: String) : WordEdit {
        override val thread: String get() = "note"
    }
}

/** A change of the whole card: its style, its picture, its shape and what a finger moved. */
internal sealed interface SceneEdit : CardEdit {
    data class Dress(val look: CardLook, val painting: String? = null) : SceneEdit

    data class Mix(val seed: Long) : SceneEdit

    data class Ground(val ground: CardGround) : SceneEdit

    /** Another picture. [photo] is the file of a photo of the member. */
    data class Picture(val picture: CardPicture, val photo: String? = null) : SceneEdit

    data class Shape(val ratio: CardRatio) : SceneEdit

    data class Move(val moves: CardMoves) : SceneEdit

    /** The place and the size of the picture in its frame. */
    data class Aim(val panX: Int?, val panY: Int?, val zoom: Int) : SceneEdit
}
