package com.novelrealm.mobile.feature.forge.ground

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.data.card.recipe.CardFrame
import com.novelrealm.mobile.core.data.card.recipe.CardMatter
import com.novelrealm.mobile.core.designsystem.tile.NrTileSize
import com.novelrealm.mobile.core.designsystem.toolpanel.NrHelpLine
import com.novelrealm.mobile.feature.forge.edit.CardLevel
import com.novelrealm.mobile.feature.forge.edit.CardTint
import com.novelrealm.mobile.feature.forge.edit.LookEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.panel.ChoiceTile
import com.novelrealm.mobile.feature.forge.panel.ChoiceTiles
import com.novelrealm.mobile.feature.forge.panel.Choices
import com.novelrealm.mobile.feature.forge.panel.LevelRow
import com.novelrealm.mobile.feature.forge.panel.TintRow
import com.novelrealm.mobile.feature.forge.tile.TileCard
import com.novelrealm.mobile.feature.forge.tile.sample

/** A fine matter shows on a piece of the card, this many times larger than the whole of it would be. */
private const val CLOSER = 2.8f

private val CardMatter.label: Int get() = when (this) {
    CardMatter.SMOOTH -> R.string.forge_matter_smooth_label
    CardMatter.PAPER -> R.string.forge_matter_paper_label
    CardMatter.CLOTH -> R.string.forge_matter_cloth_label
    CardMatter.RAIN -> R.string.forge_matter_rain_label
    CardMatter.STARS -> R.string.forge_matter_stars_label
    CardMatter.SNOW -> R.string.forge_matter_snow_label
}

private val CardFrame.label: Int get() = when (this) {
    CardFrame.NONE -> R.string.common_none
    CardFrame.LINE -> R.string.forge_frame_line_label
    CardFrame.ENGRAVED -> R.string.forge_frame_engraved_label
    CardFrame.MOUNT -> R.string.forge_frame_mount_label
}

@Composable
internal fun ColumnScope.MatterPage(state: ForgeUiState, onAction: (ForgeAction) -> Unit) {
    val draft = state.work?.draft ?: return
    val look = state.recipe?.look ?: return

    ChoiceTiles(state, onAction, Choices(state.offer?.matters.orEmpty(), look.matter)) { matter ->
        ChoiceTile(stringResource(matter.label), LookEdit.Matter(matter),
            TileCard(draft.sample(matter), CardMode.GROUND, CLOSER), NrTileSize.matter)
    }

    if (look.matter != CardMatter.SMOOTH) LevelRow(CardLevel.MATTER, state, onAction)
}

@Composable
internal fun ColumnScope.FramePage(state: ForgeUiState, onAction: (ForgeAction) -> Unit) {
    val draft = state.work?.draft ?: return
    val look = draft.recipe.look

    if (state.offer?.framed == false) return NrHelpLine(stringResource(R.string.forge_frame_etching_help))

    ChoiceTiles(state, onAction, Choices(CardFrame.entries, look.frame)) { frame ->
        val edit = LookEdit.Frame(frame)
        val worn = with(state) { draft.edited(edit) }

        ChoiceTile(stringResource(frame.label), edit, worn.sample())
    }

    if (look.frame != CardFrame.NONE) TintRow(CardTint.FRAME, state, onAction)
}
