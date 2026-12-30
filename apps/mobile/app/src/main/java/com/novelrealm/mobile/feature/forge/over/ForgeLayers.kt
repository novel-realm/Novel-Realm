package com.novelrealm.mobile.feature.forge.over

import androidx.compose.runtime.Composable
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetPresence
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.tile.StyleDesk
import com.novelrealm.mobile.feature.forge.view.ForgeLayer

/** What stands over the editor: a sheet, the menu of a style or a dialog, one at a time. */
@Composable
internal fun ForgeLayers(state: ForgeUiState, onAction: (ForgeAction) -> Unit) {
    val desk = StyleDesk(state, onAction)
    val layer = state.view.layer
    val close = { onAction(ForgeAction.Show(state.view.copy(layer = null))) }

    NrSheetPresence(layer as? ForgeLayer.Styles, close) { _, exit -> StylesSheet(desk, exit) }
    NrSheetPresence(layer as? ForgeLayer.Paintings, close) { _, exit -> PaintingsSheet(state, onAction, exit) }

    StyleMenu((layer as? ForgeLayer.Menu)?.let { menu -> state.shelf.styles.find { it.id == menu.id } }, desk, close)

    when (layer) {
        is ForgeLayer.Rename -> RenameDialog(layer.id, desk, close)
        ForgeLayer.Correction -> CorrectionDialog(state, onAction, close)
        else -> Unit
    }
}
