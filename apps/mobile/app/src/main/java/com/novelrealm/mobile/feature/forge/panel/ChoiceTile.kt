package com.novelrealm.mobile.feature.forge.panel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.DpSize
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.designsystem.tile.NrTile
import com.novelrealm.mobile.core.designsystem.tile.NrTileEvents
import com.novelrealm.mobile.core.designsystem.tile.NrTileRow
import com.novelrealm.mobile.core.designsystem.tile.NrTileRowSpec
import com.novelrealm.mobile.core.designsystem.tile.NrTileSize
import com.novelrealm.mobile.core.designsystem.tile.NrTileSpec
import com.novelrealm.mobile.feature.forge.edit.CardEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.tile.TileCard
import com.novelrealm.mobile.feature.forge.tile.TilePicture

/** What a card can wear, and which of them is [worn] now. */
@Immutable
internal data class Choices<T>(val all: List<T>, val worn: T)

/** A choice drawn with the member's own card: its name and the edit it makes. */
@Immutable
internal data class ChoiceTile(
    val label: String,
    val edit: CardEdit,
    val card: TileCard,
    val size: DpSize = NrTileSize.choice,
) {
    constructor(label: String, edit: CardEdit, draft: CardDraft) : this(label, edit, TileCard(draft))
}

/** A row of [choices], each made a tile by [tile]. */
@Composable
internal fun <T : Enum<T>> ChoiceTiles(state: ForgeUiState, onAction: (ForgeAction) -> Unit, choices: Choices<T>,
    tile: @Composable (T) -> ChoiceTile) {
    val row = NrTileRowSpec(choices.all, { it.name }, chosen = choices.all.indexOf(choices.worn))

    NrTileRow(row) { choice, place ->
        val shown = tile(choice)

        NrTile(NrTileSpec(shown.label, shown.size, choice == choices.worn),
            NrTileEvents({ onAction(ForgeAction.Edit(shown.edit)) }), place) {
            TilePicture(shown.card, shown.size.width, state.tiles)
        }
    }
}
