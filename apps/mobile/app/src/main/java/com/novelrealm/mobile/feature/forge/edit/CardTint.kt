package com.novelrealm.mobile.feature.forge.edit

import com.novelrealm.mobile.core.carddraw.press.CardColors
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardPen

private val GOLD = CardColor("#D8B36A")
private val YELLOW = CardColor("#FFD84D")
private val BLUE = CardColor("#7CC4FF")
private val RED = CardColor("#FF6B6B")
private val GREEN = CardColor("#8FE3A8")

private val GROUNDS = listOf(CardColor.KEY, CardColor.SECOND, CardColor.MID, CardColor.DEEP, CardColor.PALE,
    CardColor.PAPER, CardColor.CHALK, CardColor.SLATE, CardColor.NIGHT)
private val INKS = listOf(CardColor.LIGHT, CardColor.DARK, CardColor.SECOND, CardColor.KEY, GOLD, YELLOW)
private val ACCENTS = listOf(CardColor.SECOND, CardColor.KEY, GOLD, BLUE, RED, GREEN)

/** What a row of colours sets, with the colours it offers after those the member picked last. */
internal enum class CardTint(val choices: List<CardColor>) {
    GROUND(GROUNDS), LETTERS(INKS), MARK(ACCENTS), DECOR(ACCENTS), FRAME(ACCENTS);

    fun of(look: CardLook): CardColor = when (this) {
        GROUND -> look.tint
        LETTERS -> look.ink
        MARK -> look.mark
        DECOR -> look.accent
        FRAME -> look.frameColor
    }

    fun on(look: CardLook, color: CardColor): CardLook = when (this) {
        GROUND -> look.copy(tint = color)
        LETTERS -> look.copy(ink = color)
        MARK -> look.copy(mark = color)
        DECOR -> look.copy(accent = color)
        FRAME -> look.copy(frameColor = color)
    }

    /** An automatic colour depends on the picture behind the words. */
    fun seen(colors: CardColors, pen: CardPen?): Int = when (this) {
        GROUND -> colors.ground
        LETTERS -> colors.ink
        MARK -> if (pen == CardPen.MARKER) colors.mark else colors.line
        DECOR -> colors.accent
        FRAME -> colors.frame
    }
}

/** What a voice is written in, on or off. */
internal enum class CardFace {
    BOLD, ITALIC, CAPITALS;

    fun of(look: CardLook): Boolean = when (this) {
        BOLD -> look.bold
        ITALIC -> look.italic
        CAPITALS -> look.capitals
    }

    fun turned(look: CardLook): CardLook = when (this) {
        BOLD -> look.copy(bold = !look.bold)
        ITALIC -> look.copy(italic = !look.italic)
        CAPITALS -> look.copy(capitals = !look.capitals)
    }
}
