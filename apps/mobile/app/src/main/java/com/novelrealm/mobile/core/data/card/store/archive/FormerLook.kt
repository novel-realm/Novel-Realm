package com.novelrealm.mobile.core.data.card.store.archive

import com.novelrealm.mobile.core.data.card.recipe.CardAlign
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import kotlinx.serialization.Serializable

@Serializable
internal data class FormerLook(
    val template: String,
    val tint: String = "AUTO",
    val family: String? = null,
    val italic: Boolean? = null,
    val align: String? = null,
) {
    fun look(): CardLook {
        val base = when (template) {
            "VOILE", "CONTREJOUR" -> CardStyle.GREAT_SKY.look
            "FENETRE" -> CardStyle.HALF.look
            "LUEUR" -> CardStyle.SILENCE.look.copy(voice = CardVoice.ROMAN)
            "PAGE" -> CardStyle.PAGE.look
            else -> throw IllegalArgumentException("Unknown card template")
        }

        return base.copy(
            tint = color(base.tint),
            voice = if (family == "SANS") CardVoice.MODERN else base.voice,
            italic = italic ?: base.italic,
            align = when (align) {
                "START" -> CardAlign.LEFT
                "CENTER" -> CardAlign.CENTER
                "END" -> CardAlign.RIGHT
                else -> base.align
            },
        )
    }

    private fun color(default: CardColor) = when (tint) {
        "PAPER" -> CardColor.PAPER
        "NIGHT" -> CardColor.NIGHT
        "PALETTE_1" -> CardColor.KEY
        "PALETTE_2" -> CardColor.SECOND
        "PALETTE_3" -> CardColor.MID
        else -> default
    }
}
