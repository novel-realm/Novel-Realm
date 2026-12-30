package com.novelrealm.mobile.core.data.card.recipe

import kotlinx.serialization.Serializable

/**
 * A colour of a recipe: a role that every novel fills with its own palette, a fixed paper, or a colour picked by hand,
 * written `#RRGGBB`.
 */
@Serializable
@JvmInline
value class CardColor(val value: String) {
    val picked: Boolean get() = PICKED.matches(value)

    val known: Boolean get() = picked || value in ROLES

    companion object {
        val AUTO = CardColor("auto")
        val KEY = CardColor("key")
        val SECOND = CardColor("second")
        val MID = CardColor("mid")
        val DEEP = CardColor("deep")
        val PALE = CardColor("pale")
        val LIGHT = CardColor("light")
        val DARK = CardColor("dark")
        val PAPER = CardColor("paper")
        val CHALK = CardColor("chalk")
        val SLATE = CardColor("slate")
        val NIGHT = CardColor("night")

        private val PICKED = Regex("#[0-9A-F]{6}")
        private val ROLES =
            listOf(AUTO, KEY, SECOND, MID, DEEP, PALE, LIGHT, DARK, PAPER, CHALK, SLATE, NIGHT)
                .mapTo(HashSet()) { it.value }
    }
}
