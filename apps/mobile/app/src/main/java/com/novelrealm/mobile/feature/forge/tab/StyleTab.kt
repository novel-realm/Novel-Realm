package com.novelrealm.mobile.feature.forge.tab

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Casino
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.dressing.still
import com.novelrealm.mobile.core.designsystem.chip.NrToolChips
import com.novelrealm.mobile.core.designsystem.choice.NrChoice
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceGroup
import com.novelrealm.mobile.core.designsystem.tile.NrTile
import com.novelrealm.mobile.core.designsystem.tile.NrTileEvents
import com.novelrealm.mobile.core.designsystem.tile.NrTileIcon
import com.novelrealm.mobile.core.designsystem.tile.NrTileMark
import com.novelrealm.mobile.core.designsystem.tile.NrTileRow
import com.novelrealm.mobile.core.designsystem.tile.NrTileRowLayout
import com.novelrealm.mobile.core.designsystem.tile.NrTileRowSpec
import com.novelrealm.mobile.core.designsystem.tile.NrTileSize
import com.novelrealm.mobile.core.designsystem.tile.NrTileSpec
import com.novelrealm.mobile.feature.forge.edit.SceneEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.editor.StyleCommand
import com.novelrealm.mobile.feature.forge.tile.ForgeStyle
import com.novelrealm.mobile.feature.forge.tile.StyleDesk
import com.novelrealm.mobile.feature.forge.tile.StyleTile
import com.novelrealm.mobile.feature.forge.tile.TileCard
import com.novelrealm.mobile.feature.forge.tile.TilePicture
import com.novelrealm.mobile.feature.forge.tile.fittingStyles
import com.novelrealm.mobile.feature.forge.tile.keptStyles
import com.novelrealm.mobile.feature.forge.tile.sample
import com.novelrealm.mobile.feature.forge.tile.wears
import com.novelrealm.mobile.feature.forge.view.ForgeLayer
import com.novelrealm.mobile.feature.forge.view.StylePage
import kotlin.random.Random

/** An entry of the row of styles: a style, or something to do with them. */
private sealed interface StyleEntry {
    val key: String

    data object Mix : StyleEntry {
        override val key = "mix"
    }

    data object All : StyleEntry {
        override val key = "all"
    }

    data object Keep : StyleEntry {
        override val key = "keep"
    }

    data class Wear(val style: ForgeStyle) : StyleEntry {
        override val key get() = "style-${style.key}"
    }
}

private val StylePage.label: Int get() = when (this) {
    StylePage.SENTENCE -> R.string.forge_style_sentence_label
    StylePage.MINE -> R.string.forge_style_mine_label
}

/** The styles that suit the sentence, or those of the member. */
@Composable
internal fun ColumnScope.StyleTab(state: ForgeUiState, onAction: (ForgeAction) -> Unit) {
    val desk = StyleDesk(state, onAction)
    val pages = StylePage.entries.map { NrChoice(it, stringResource(it.label)) }
    val kept = state.keptStyles.map(StyleEntry::Wear)
    val entries = when (state.view.stylePage) {
        StylePage.MINE -> listOf(StyleEntry.Keep) + kept
        StylePage.SENTENCE ->
            listOf(StyleEntry.Mix) + kept + state.fittingStyles.map(StyleEntry::Wear) + StyleEntry.All
    }

    NrToolChips(NrChoiceGroup(pages, state.view.stylePage), { onAction(ForgeAction.Show(state.view.paged(it))) })
    NrTileRow(NrTileRowSpec(entries, { it.key }, NrTileRowLayout.Styles, state.worn(entries))) { entry, place ->
        when (entry) {
            StyleEntry.Mix -> NrTile(NrTileSpec(stringResource(R.string.forge_style_mix_label), NrTileSize.styleAction,
                icon = NrTileIcon(Icons.Filled.Casino, highlighted = true)),
                NrTileEvents({ onAction(ForgeAction.Edit(SceneEdit.Mix(Random.nextLong()))) }), place)
            StyleEntry.All -> NrTile(NrTileSpec(stringResource(R.string.forge_style_all_label), NrTileSize.styleAction,
                icon = NrTileIcon(Icons.Filled.Apps)), NrTileEvents({ desk.show(ForgeLayer.Styles) }), place)
            StyleEntry.Keep -> KeepTile(state, onAction, place)
            is StyleEntry.Wear -> StyleTile(entry.style, NrTileSize.style, desk, place)
        }
    }
}

/** The place of the style that has the ring, null as long as the card is not known. */
private fun ForgeUiState.worn(entries: List<StyleEntry>): Int? =
    if (work == null) null else entries.indexOfFirst { it is StyleEntry.Wear && wears(it.style) }

/** The card itself, to keep as a style; faint once it is one. */
@Composable
private fun KeepTile(state: ForgeUiState, onAction: (ForgeAction) -> Unit, modifier: Modifier = Modifier) {
    val draft = state.work?.draft ?: return
    val done = state.shelf.styles.any { draft.recipe.still(it.look) }
    val spec = NrTileSpec(stringResource(R.string.forge_style_keep_label), NrTileSize.style, mark = NrTileMark.Add,
        enabled = !done)

    NrTile(spec, NrTileEvents({ onAction(ForgeAction.Style(StyleCommand.Keep)) }), modifier) {
        TilePicture(TileCard(draft.sample()), spec.size.width, state.tiles)
    }
}
