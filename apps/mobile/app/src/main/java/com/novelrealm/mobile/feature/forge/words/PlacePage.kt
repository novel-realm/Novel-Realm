package com.novelrealm.mobile.feature.forge.words

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.recipe.CardAlign
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.designsystem.editor.NrEditorGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.feature.forge.edit.CardLevel
import com.novelrealm.mobile.feature.forge.edit.LookEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.panel.LevelRow
import com.novelrealm.mobile.feature.forge.panel.SegmentRow
import com.novelrealm.mobile.feature.forge.panel.ToolRows

private val CardAlign.label: Int get() = when (this) {
    CardAlign.LEFT -> R.string.forge_align_left_label
    CardAlign.CENTER -> R.string.forge_align_center_label
    CardAlign.RIGHT -> R.string.forge_align_right_label
    CardAlign.WIDE -> R.string.forge_align_wide_label
}

private val CardPlace.label: Int get() = when (this) {
    CardPlace.TOP -> R.string.forge_place_top_label
    CardPlace.BOTTOM -> R.string.forge_place_bottom_label
    CardPlace.AUTO, CardPlace.MIDDLE -> R.string.forge_place_middle_label
}

/** The size of the words, the side they keep to and their height on the card, where the look leaves them the choice. */
@Composable
internal fun ColumnScope.PlacePage(state: ForgeUiState, onAction: (ForgeAction) -> Unit) {
    val look = state.recipe?.look ?: return
    val offer = state.offer ?: return
    val stands = state.stage.card?.sheet?.place ?: look.place

    ToolRows {
        LevelRow(CardLevel.SIZE, state, onAction, Modifier.heightIn(min = NrEditorGeometry.roomySlider))

        Column(Modifier.padding(top = NrSpace.xs), Arrangement.spacedBy(NrSpace.sm)) {
            if (offer.aligns.isNotEmpty()) {
                SegmentRow(offer.aligns, look.align, { it.label }) { onAction(ForgeAction.Edit(LookEdit.Align(it))) }
            }

            if (offer.places.isNotEmpty()) {
                SegmentRow(offer.places, stands, { it.label }) { onAction(ForgeAction.Edit(LookEdit.Place(it))) }
            }
        }
    }
}
