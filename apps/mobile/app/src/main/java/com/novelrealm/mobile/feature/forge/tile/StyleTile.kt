package com.novelrealm.mobile.feature.forge.tile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.dressing.SentenceShape
import com.novelrealm.mobile.core.data.card.dressing.like
import com.novelrealm.mobile.core.data.card.dressing.wear
import com.novelrealm.mobile.core.data.card.dressing.wears
import com.novelrealm.mobile.core.data.card.prints.styles.SavedStyle
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.designsystem.tile.NrTile
import com.novelrealm.mobile.core.designsystem.tile.NrTileEvents
import com.novelrealm.mobile.core.designsystem.tile.NrTileMark
import com.novelrealm.mobile.core.designsystem.tile.NrTileSpec
import com.novelrealm.mobile.feature.forge.edit.SceneEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.view.ForgeLayer

private val CardStyle.label: Int get() = when (this) {
    CardStyle.GREAT_SKY -> R.string.forge_style_great_sky_label
    CardStyle.PAGE -> R.string.forge_style_page_label
    CardStyle.ETCHING -> R.string.forge_style_etching_label
    CardStyle.MONOCHROME -> R.string.forge_style_monochrome_label
    CardStyle.ANNOTATED -> R.string.forge_style_annotated_label
    CardStyle.HALF -> R.string.forge_style_half_label
    CardStyle.POSTER -> R.string.forge_style_poster_label
    CardStyle.SYSTEM -> R.string.forge_style_system_label
    CardStyle.STRIPS -> R.string.forge_style_strips_label
    CardStyle.BOOK -> R.string.forge_style_book_label
    CardStyle.SILENCE -> R.string.forge_style_silence_label
}

/** A style to wear: one of the app, or one the member [kept]. */
@Immutable
internal data class ForgeStyle(val look: CardLook, val label: Int? = null, val kept: SavedStyle? = null) {
    val key: String get() = look.style

    companion object {
        fun of(style: CardStyle) = ForgeStyle(style.look, style.label)

        fun of(style: SavedStyle) = ForgeStyle(style.look, kept = style)
    }
}

/** The styles of the member. */
internal val ForgeUiState.keptStyles: List<ForgeStyle> get() = shelf.styles.map(ForgeStyle::of)

/** Those of the app that suit the sentence, the best first. */
internal val ForgeUiState.fittingStyles: List<ForgeStyle>
    get() = SentenceShape.of(sentence).styles.filter(limits::allows).map(ForgeStyle::of)

/**
 * Whether the card wears [style]: a style of the member that is just like the card, which it may have given, takes the
 * ring from the one the look comes from.
 */
internal fun ForgeUiState.wears(style: ForgeStyle): Boolean {
    val look = work?.draft?.recipe?.look ?: return false
    val twins = shelf.styles.map { it.look }.filter(look::like)
    val twin = twins.find { it.style == look.style } ?: twins.firstOrNull()

    return if (twin == null) look.wears(style.look) else twin.style == style.key
}

/** The card of the member wearing a [style]; one of their own opens its menu under a long press. */
@Composable
internal fun StyleTile(style: ForgeStyle, size: DpSize, desk: StyleDesk, modifier: Modifier = Modifier) {
    val state = desk.state
    val menu = style.kept?.let { kept -> { desk.show(ForgeLayer.Menu(kept.id)) } }
    val spec = NrTileSpec(style.name(), size, state.wears(style),
        mark = NrTileMark.First.takeIf { style.kept?.first == true })

    NrTile(spec, NrTileEvents({ desk.onWear(style) }, menu, stringResource(R.string.forge_style_menu_action)),
        modifier) {
        StylePicture(style, size, state)
    }
}

@Composable
internal fun StylePicture(style: ForgeStyle, size: DpSize, state: ForgeUiState) {
    val draft = state.work?.draft ?: return
    val worn = draft.recipe.wear(state.limits.dress(style.look), style.kept?.painting)

    TilePicture(TileCard(draft.sample(worn)), size.width, state.tiles)
}

@Composable
@ReadOnlyComposable
internal fun ForgeStyle.name(): String = kept?.name ?: label?.let { stringResource(it) }.orEmpty()

/** What a list of styles knows of the editor, and what a touch on one of them does. */
@Immutable
internal data class StyleDesk(val state: ForgeUiState, val onAction: (ForgeAction) -> Unit,
    val onWear: (ForgeStyle) -> Unit = { onAction(it.worn) }) {
    fun show(layer: ForgeLayer) = onAction(ForgeAction.Show(state.view.copy(layer = layer)))
}

internal val ForgeStyle.worn: ForgeAction get() = ForgeAction.Edit(SceneEdit.Dress(look, kept?.painting))
