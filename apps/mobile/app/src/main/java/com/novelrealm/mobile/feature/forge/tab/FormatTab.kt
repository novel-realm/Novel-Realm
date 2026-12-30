package com.novelrealm.mobile.feature.forge.tab

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.designsystem.tile.NrTile
import com.novelrealm.mobile.core.designsystem.tile.NrTileEvents
import com.novelrealm.mobile.core.designsystem.tile.NrTileRow
import com.novelrealm.mobile.core.designsystem.tile.NrTileRowLayout
import com.novelrealm.mobile.core.designsystem.tile.NrTileRowSpec
import com.novelrealm.mobile.core.designsystem.tile.NrTileSize
import com.novelrealm.mobile.core.designsystem.tile.NrTileSpec
import com.novelrealm.mobile.feature.forge.edit.SceneEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.tile.TileCard
import com.novelrealm.mobile.feature.forge.tile.TilePicture

/** A shape on its tile: what it is for, and its size among the others. */
private data class ShapeTile(val label: Int, val size: DpSize)

private val CardRatio.tile: ShapeTile get() = when (this) {
    CardRatio.PORTRAIT -> ShapeTile(R.string.forge_format_post_label, NrTileSize.portrait)
    CardRatio.SQUARE -> ShapeTile(R.string.forge_format_square_label, NrTileSize.square)
    CardRatio.STORY -> ShapeTile(R.string.forge_format_story_label, NrTileSize.story)
}

/** The shape of the card, each drawn with the card as it would be. */
@Composable
internal fun ColumnScope.FormatTab(state: ForgeUiState, onAction: (ForgeAction) -> Unit) {
    val draft = state.work?.draft ?: return

    NrTileRow(NrTileRowSpec(CardRatio.entries, { it }, NrTileRowLayout.Shapes)) { ratio, place ->
        val tile = ratio.tile
        val edit = SceneEdit.Shape(ratio)
        val shaped = with(state) { draft.edited(edit) }

        NrTile(NrTileSpec(stringResource(tile.label), tile.size, ratio == draft.recipe.ratio),
            NrTileEvents({ onAction(ForgeAction.Edit(edit)) }), place) {
            TilePicture(TileCard(shaped, CardMode.FULL), tile.size.width, state.tiles)
        }
    }
}
