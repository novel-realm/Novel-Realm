package com.novelrealm.mobile.core.data.card.recipe

import kotlinx.serialization.Serializable

/**
 * Everything a style decides. A null [dim], [split] or [markStrength] lets the card choose. [selfMarks] marks the end
 * of the sentence until the member marks words of their own.
 */
@Serializable
data class CardLook(
    val style: String = "",
    @Serializable(GroundWire::class) val ground: CardGround = CardGround.PLAIN,
    val tint: CardColor = CardColor.AUTO,
    val ink: CardColor = CardColor.AUTO,
    val accent: CardColor = CardColor.AUTO,
    val mark: CardColor = CardColor.AUTO,
    val frameColor: CardColor = CardColor.AUTO,
    val markStrength: Int? = null,
    val dim: Int? = null,
    val blur: Int = 0,
    val split: Float? = null,
    @Serializable(GlowWire::class) val glow: CardGlow = CardGlow.CORNER,
    @Serializable(MatterWire::class) val matter: CardMatter = CardMatter.SMOOTH,
    val matterStrength: Int = MATTER_STRENGTH,
    @Serializable(FrameWire::class) val frame: CardFrame = CardFrame.NONE,
    @Serializable(VoiceWire::class) val voice: CardVoice = CardVoice.ROMAN,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val capitals: Boolean = false,
    val size: Float = 1f,
    @Serializable(AlignWire::class) val align: CardAlign = CardAlign.LEFT,
    @Serializable(PlaceWire::class) val place: CardPlace = CardPlace.AUTO,
    @Serializable(DecorWire::class) val decor: CardDecor = CardDecor.NONE,
    @Serializable(SignatureWire::class) val signature: CardSignature = CardSignature.LEFT,
    val selfMarks: Boolean = false,
) {
    companion object {
        const val MATTER_STRENGTH = 55
        const val MARK_STRENGTH = 70
    }
}
