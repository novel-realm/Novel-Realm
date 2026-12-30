package com.novelrealm.mobile.feature.forge.tab

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.chip.NrToolChips
import com.novelrealm.mobile.core.designsystem.choice.NrChoice
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceGroup
import com.novelrealm.mobile.core.designsystem.editor.NrEditorGeometry
import com.novelrealm.mobile.core.designsystem.toolpanel.NrHelpLine
import com.novelrealm.mobile.feature.forge.edit.CardTint
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.ground.EffectPage
import com.novelrealm.mobile.feature.forge.ground.FramePage
import com.novelrealm.mobile.feature.forge.ground.MatterPage
import com.novelrealm.mobile.feature.forge.ground.PicturePage
import com.novelrealm.mobile.feature.forge.panel.TintRow
import com.novelrealm.mobile.feature.forge.view.GroundPage

private val GroundPage.label: Int get() = when (this) {
    GroundPage.PICTURE -> R.string.forge_ground_picture_label
    GroundPage.EFFECT -> R.string.forge_ground_effect_label
    GroundPage.COLOR -> R.string.forge_color_label
    GroundPage.MATTER -> R.string.forge_ground_matter_label
    GroundPage.FRAME -> R.string.forge_ground_frame_label
}

/** What the words stand on. */
@Composable
internal fun ColumnScope.GroundTab(state: ForgeUiState, onAction: (ForgeAction) -> Unit) {
    val pages = GroundPage.entries.map { NrChoice(it, stringResource(it.label)) }

    NrToolChips(NrChoiceGroup(pages, state.view.groundPage), { onAction(ForgeAction.Show(state.view.paged(it))) })

    when (state.view.groundPage) {
        GroundPage.PICTURE -> PicturePage(state, onAction)
        GroundPage.EFFECT -> EffectPage(state, onAction)
        GroundPage.COLOR -> if (state.offer?.tinted == false) NrHelpLine(stringResource(R.string.forge_tint_cover_help))
            else TintRow(CardTint.GROUND, state, onAction, Modifier.heightIn(min = NrEditorGeometry.roomyColors))
        GroundPage.MATTER -> MatterPage(state, onAction)
        GroundPage.FRAME -> FramePage(state, onAction)
    }
}
