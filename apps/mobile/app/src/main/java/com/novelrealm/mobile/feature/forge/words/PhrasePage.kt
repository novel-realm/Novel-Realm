package com.novelrealm.mobile.feature.forge.words

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.icon.NrGlyphs
import com.novelrealm.mobile.core.designsystem.tile.NrTile
import com.novelrealm.mobile.core.designsystem.tile.NrTileEvents
import com.novelrealm.mobile.core.designsystem.tile.NrTileIcon
import com.novelrealm.mobile.core.designsystem.tile.NrTileRow
import com.novelrealm.mobile.core.designsystem.tile.NrTileRowSpec
import com.novelrealm.mobile.core.designsystem.tile.NrTileSize
import com.novelrealm.mobile.core.designsystem.tile.NrTileSpec
import com.novelrealm.mobile.core.designsystem.toolpanel.NrHelpLine
import com.novelrealm.mobile.feature.forge.edit.WordEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.view.ForgeLayer

private enum class PhraseTool(val label: Int, val icon: ImageVector) {
    SHORTEN(R.string.forge_phrase_shorten_label, Icons.Outlined.ContentCut),
    CORRECT(R.string.forge_phrase_correct_label, Icons.Outlined.Edit),
    RESTORE(R.string.forge_phrase_restore_label, NrGlyphs.Restore),
}

/** The sentence itself. Shortening is what a finger does on the card while this page is open. */
@Composable
internal fun ColumnScope.PhrasePage(state: ForgeUiState, onAction: (ForgeAction) -> Unit) {
    NrTileRow(NrTileRowSpec(PhraseTool.entries, { it })) { tool, place ->
        val spec = NrTileSpec(stringResource(tool.label), NrTileSize.action,
            chosen = true.takeIf { tool == PhraseTool.SHORTEN }, icon = NrTileIcon(tool.icon))

        NrTile(spec, NrTileEvents({
            when (tool) {
                PhraseTool.SHORTEN -> Unit
                PhraseTool.CORRECT -> onAction(ForgeAction.Show(state.view.copy(layer = ForgeLayer.Correction)))
                PhraseTool.RESTORE -> onAction(ForgeAction.Edit(WordEdit.Restore))
            }
        }), place)
    }

    if (state.recipe?.words?.kept == null) NrHelpLine(stringResource(R.string.forge_phrase_shorten_help))
}
