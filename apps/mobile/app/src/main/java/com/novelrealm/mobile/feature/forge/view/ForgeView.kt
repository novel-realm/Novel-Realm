package com.novelrealm.mobile.feature.forge.view

import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.data.card.recipe.PenWire
import kotlinx.serialization.Serializable

/**
 * Where the member is in La Forge. Each tab keeps its page; [pen] is null for the eraser; [alone], the card fills the
 * screen. [held] wears the ring and [layer] covers the tools.
 */
@Serializable
internal data class ForgeView(
    val tab: ForgeTab = ForgeTab.STYLE,
    val stylePage: StylePage = StylePage.SENTENCE,
    val groundPage: GroundPage = GroundPage.PICTURE,
    val textPage: TextPage = TextPage.VOICE,
    @Serializable(PenWire::class) val pen: CardPen? = CardPen.MARKER,
    val alone: Boolean = false,
    val held: CardPiece? = null,
    @Serializable(ForgeLayerSaver::class) val layer: ForgeLayer? = null,
) {
    /** Whether a finger takes the words one by one. */
    val byWord: Boolean get() = tab == ForgeTab.TEXT && textPage.words && !alone

    /** Whether the card shows its whole sentence, the words cut out fainter than those kept. */
    val shortening: Boolean get() = byWord && textPage == TextPage.PHRASE

    val picker: ForgeLayer.Picker? get() = layer as? ForgeLayer.Picker

    fun opened(tab: ForgeTab): ForgeView = copy(tab = tab, layer = null).resting()

    fun paged(page: StylePage): ForgeView = copy(tab = ForgeTab.STYLE, stylePage = page).resting()

    fun paged(page: GroundPage): ForgeView = copy(tab = ForgeTab.GROUND, groundPage = page).resting()

    fun paged(page: TextPage): ForgeView =
        copy(tab = ForgeTab.TEXT, textPage = page, held = CardPiece.TEXT.takeUnless { page.words })

    fun marking(): ForgeView = copy(layer = null).paged(TextPage.MARK)

    fun aloneOnScreen(): ForgeView = copy(alone = true, held = null, layer = picker)

    fun toggleTools(): ForgeView = if (alone) copy(alone = false).resting() else aloneOnScreen()

    /** One step back: what covers the tools, then the card alone; null when only the editor is left to close. */
    fun back(): ForgeView? = when {
        alone && layer is ForgeLayer.Picker -> toggleTools()
        layer != null -> copy(layer = null)
        alone -> toggleTools()
        else -> null
    }

    /** The ring stands on what the open tool changes. */
    private fun resting(): ForgeView = copy(
        held = when (tab) {
            ForgeTab.GROUND -> CardPiece.PICTURE
            ForgeTab.TEXT -> CardPiece.TEXT
            ForgeTab.SIGNATURE -> CardPiece.SIGNATURE
            ForgeTab.STYLE, ForgeTab.FORMAT -> null
        },
    )
}
