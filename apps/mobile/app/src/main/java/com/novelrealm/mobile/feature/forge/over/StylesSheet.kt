package com.novelrealm.mobile.feature.forge.over

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.carddraw.picture.art.Painting
import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.designsystem.editor.NrEditorGeometry
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.tile.NrTile
import com.novelrealm.mobile.core.designsystem.tile.NrTileEvents
import com.novelrealm.mobile.core.designsystem.tile.NrTileSpec
import com.novelrealm.mobile.feature.forge.edit.SceneEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.tile.ForgeStyle
import com.novelrealm.mobile.feature.forge.tile.StyleDesk
import com.novelrealm.mobile.feature.forge.tile.StyleTile
import com.novelrealm.mobile.feature.forge.tile.TileCard
import com.novelrealm.mobile.feature.forge.tile.TilePicture
import com.novelrealm.mobile.feature.forge.tile.keptStyles
import com.novelrealm.mobile.feature.forge.tile.sample
import com.novelrealm.mobile.feature.forge.tile.worn

private val GROUP_GAP = NrSpace.sm + NrSpace.hair

/** Every style, those of the member first. */
@Composable
internal fun StylesSheet(desk: StyleDesk, exit: NrSheetExit) {
    val state = desk.state
    val mine = state.keptStyles
    val ours = state.limits.styles.map(ForgeStyle::of)
    val wearing = desk.copy(onWear = { style ->
        desk.onAction(style.worn)
        exit.leave()
    })

    NrSheet(tileSheet(R.string.forge_styles_title), exit, Modifier.padding(top = NrEditorGeometry.sheetTop)) {
        TileGrid(titled = mine.isNotEmpty()) { size ->
            if (mine.isNotEmpty()) {
                title(R.string.forge_style_mine_label)
                styles(mine, size, wearing)
                title(R.string.forge_styles_ours_title, Modifier.padding(top = GROUP_GAP))
            }

            styles(ours, size, wearing)
        }
    }
}

@Composable
private fun tileSheet(title: Int) =
    NrSheetSpec(stringResource(title), initiallyExpanded = true, allowPartial = false, handled = true)

private fun LazyGridScope.title(title: Int, modifier: Modifier = Modifier) {
    item(key = title, span = { GridItemSpan(maxLineSpan) }) {
        NrText(NrTextRole.Label, stringResource(title), modifier.semantics { heading() },
            NrTextOptions(MaterialTheme.colorScheme.primary))
    }
}

private fun LazyGridScope.styles(styles: List<ForgeStyle>, size: DpSize, desk: StyleDesk) {
    items(styles, { it.key }) { style ->
        Box(Modifier.fillMaxWidth(), Alignment.Center) { StyleTile(style, size, desk) }
    }
}

/** The paintings a card can stand on. */
@Composable
internal fun PaintingsSheet(state: ForgeUiState, onAction: (ForgeAction) -> Unit, exit: NrSheetExit) {
    val draft = state.work?.draft ?: return
    val worn = state.picture?.takeIf { it.source == PictureSource.PAINTING && draft.recipe.look.ground.pictured }

    NrSheet(tileSheet(R.string.forge_picture_paintings_label), exit) {
        TileGrid { size ->
            items(Painting.entries, { it.id }) { painting ->
                val picture = CardPicture(PictureSource.PAINTING, painting.id)

                NrTile(NrTileSpec(painting.artist, size, painting.id == worn?.painting), NrTileEvents({
                    onAction(ForgeAction.Edit(SceneEdit.Picture(picture)))
                    exit.leave()
                })) {
                    TilePicture(TileCard(draft.sample(picture), CardMode.GROUND), size.width, state.tiles)
                }
            }
        }
    }
}
