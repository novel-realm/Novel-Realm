package com.novelrealm.mobile.core.data.card.recipe

import kotlin.enums.enumEntries
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** Writes a word by its wire name and reads one that this version does not know as [other]. */
open class WordWire<T>(private val words: List<T>, private val other: T) : KSerializer<T>
    where T : Enum<T>, T : CardWord {
    override val descriptor = PrimitiveSerialDescriptor("card.${other::class.simpleName}", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: T) = encoder.encodeString(value.wire)

    override fun deserialize(decoder: Decoder): T {
        val name = decoder.decodeString()

        return words.find { it.wire == name } ?: other
    }
}

object GroundWire : WordWire<CardGround>(enumEntries<CardGround>(), CardGround.PLAIN)
object MatterWire : WordWire<CardMatter>(enumEntries<CardMatter>(), CardMatter.SMOOTH)
object FrameWire : WordWire<CardFrame>(enumEntries<CardFrame>(), CardFrame.NONE)
object VoiceWire : WordWire<CardVoice>(enumEntries<CardVoice>(), CardVoice.ROMAN)
object AlignWire : WordWire<CardAlign>(enumEntries<CardAlign>(), CardAlign.LEFT)
object PlaceWire : WordWire<CardPlace>(enumEntries<CardPlace>(), CardPlace.AUTO)
object DecorWire : WordWire<CardDecor>(enumEntries<CardDecor>(), CardDecor.NONE)
object SignatureWire : WordWire<CardSignature>(enumEntries<CardSignature>(), CardSignature.LEFT)
object GlowWire : WordWire<CardGlow>(enumEntries<CardGlow>(), CardGlow.CORNER)
object PenWire : WordWire<CardPen>(enumEntries<CardPen>(), CardPen.MARKER)
object RatioWire : WordWire<CardRatio>(enumEntries<CardRatio>(), CardRatio.PORTRAIT)
object SourceWire : WordWire<PictureSource>(enumEntries<PictureSource>(), PictureSource.COVER)
