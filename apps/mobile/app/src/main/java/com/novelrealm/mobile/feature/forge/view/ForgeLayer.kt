package com.novelrealm.mobile.feature.forge.view

import com.novelrealm.mobile.core.designsystem.palette.NrHsv
import com.novelrealm.mobile.feature.forge.edit.CardTint
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** What opens over the tools of La Forge, one at a time. */
internal sealed interface ForgeLayer {
    data object Styles : ForgeLayer

    data object Paintings : ForgeLayer

    /** What can be done with the member's style [id]. */
    data class Menu(val id: String) : ForgeLayer

    @Serializable
    sealed interface Writing : ForgeLayer

    @Serializable
    data class Rename(val id: String) : Writing

    @Serializable
    data object Correction : Writing

    /** The free choice of a colour, in place of the page it was opened from; [touched] once one was taken there. */
    data class Picker(val target: CardTint, val color: NrHsv, val touched: Boolean = false) : ForgeLayer
}

/** Only a writing dialog reopens with the editor. Menus, sheets and the picker are transient. */
internal object ForgeLayerSaver : KSerializer<ForgeLayer?> {
    private val writing = ForgeLayer.Writing.serializer().nullable
    override val descriptor = writing.descriptor

    override fun serialize(encoder: Encoder, value: ForgeLayer?) =
        writing.serialize(encoder, value as? ForgeLayer.Writing)

    override fun deserialize(decoder: Decoder): ForgeLayer? = writing.deserialize(decoder)
}
