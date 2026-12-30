package com.novelrealm.mobile.feature.forge.words

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.carddraw.press.CardFonts
import com.novelrealm.mobile.core.carddraw.stroke.PenTiles
import com.novelrealm.mobile.core.data.card.dressing.worn
import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.designsystem.tile.NrTile
import com.novelrealm.mobile.core.designsystem.tile.NrTileEvents
import com.novelrealm.mobile.core.designsystem.tile.NrTileRow
import com.novelrealm.mobile.core.designsystem.tile.NrTileRowSpec
import com.novelrealm.mobile.core.designsystem.tile.NrTileSize
import com.novelrealm.mobile.core.designsystem.tile.NrTileSpec
import com.novelrealm.mobile.core.designsystem.toolpanel.NrHelpLine
import com.novelrealm.mobile.feature.forge.edit.CardLevel
import com.novelrealm.mobile.feature.forge.edit.CardTint
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.panel.LevelRow
import com.novelrealm.mobile.feature.forge.panel.TintRow
import com.novelrealm.mobile.feature.forge.panel.ToolRows
import com.novelrealm.mobile.feature.forge.tile.PenRequest

/** The pens of the tool, the eraser last. */
private val PENS = CardPen.entries - CardPen.MARKER_AND_PEN + null

private val CardPen?.label: Int get() = when (this) {
    CardPen.MARKER, CardPen.MARKER_AND_PEN -> R.string.forge_pen_marker_label
    CardPen.PEN -> R.string.forge_pen_pen_label
    CardPen.CIRCLE -> R.string.forge_pen_circle_label
    CardPen.BRUSH -> R.string.forge_pen_brush_label
    CardPen.COLOR -> R.string.forge_color_label
    null -> R.string.forge_pen_eraser_label
}

/** The pens that mark the words of the card, and how to use them until a word was marked once. */
@Composable
internal fun ColumnScope.MarkPage(state: ForgeUiState, onAction: (ForgeAction) -> Unit) {
    val recipe = state.recipe ?: return
    val card = state.stage.card ?: return
    val pen = state.view.pen
    val marked = recipe.words.worn(state.passage.original, recipe.look).isNotEmpty()

    NrTileRow(NrTileRowSpec(PENS, { it?.name ?: "eraser" }, chosen = PENS.indexOf(pen))) { choice, place ->
        val request = PenRequest(choice, card.sheet.colors.mark, card.sheet.colors.line)

        NrTile(NrTileSpec(stringResource(choice.label), NrTileSize.pen, choice == pen),
            NrTileEvents({ onAction(ForgeAction.Show(state.view.copy(pen = choice))) }), place) {
            PenPicture(request, card.pictures.fonts, state)
        }
    }

    if (!marked && !state.shelf.marked) NrHelpLine(stringResource(R.string.forge_mark_help))

    ToolRows {
        if (pen != null) TintRow(CardTint.MARK, state, onAction)

        if (pen == CardPen.MARKER && marked) LevelRow(CardLevel.MARKER, state, onAction)
    }
}

@Composable
private fun PenPicture(request: PenRequest, fonts: CardFonts, state: ForgeUiState) {
    val context = LocalContext.current
    val ink = MaterialTheme.colorScheme.onSurface.toArgb()
    val pens = remember(context, fonts, ink) { PenTiles(context, fonts, ink) }
    val image by produceState<ImageBitmap?>(null, request, pens) { value = state.tiles.pen(request, pens) }

    image?.let { Image(it, null, Modifier.fillMaxSize()) }
}
