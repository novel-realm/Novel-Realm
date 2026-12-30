package com.novelrealm.mobile.feature.forge.ground

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.dressing.CardOffer
import com.novelrealm.mobile.core.data.card.recipe.CardGlow
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.feature.forge.edit.CardLevel
import com.novelrealm.mobile.feature.forge.edit.CardTint
import com.novelrealm.mobile.feature.forge.edit.LookEdit
import com.novelrealm.mobile.feature.forge.edit.SceneEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.panel.ChoiceTile
import com.novelrealm.mobile.feature.forge.panel.ChoiceTiles
import com.novelrealm.mobile.feature.forge.panel.Choices
import com.novelrealm.mobile.feature.forge.panel.LevelPair
import com.novelrealm.mobile.feature.forge.panel.LevelRow
import com.novelrealm.mobile.feature.forge.panel.SegmentRow
import com.novelrealm.mobile.feature.forge.panel.TintRow
import com.novelrealm.mobile.feature.forge.panel.ToolRows
import com.novelrealm.mobile.feature.forge.tile.sample

private val CardGround.label: Int get() = when (this) {
    CardGround.COVER -> R.string.forge_ground_cover_label
    CardGround.FADE -> R.string.forge_ground_fade_label
    CardGround.HALF -> R.string.forge_ground_half_label
    CardGround.ETCHING -> R.string.forge_ground_etching_label
    CardGround.MONOCHROME -> R.string.forge_ground_monochrome_label
    CardGround.BOOK -> R.string.forge_ground_book_label
    CardGround.PLAIN -> R.string.forge_ground_plain_label
    CardGround.GLOW -> R.string.forge_ground_glow_label
    CardGround.HORIZON -> R.string.forge_ground_horizon_label
}

private val CardGlow.label: Int get() = when (this) {
    CardGlow.CORNER -> R.string.forge_glow_corner_label
    CardGlow.FLOOR -> R.string.forge_glow_floor_label
}

/** How the picture is shown, or what is drawn without one, and what sets each of them. */
@Composable
internal fun ColumnScope.EffectPage(state: ForgeUiState, onAction: (ForgeAction) -> Unit) {
    val draft = state.work?.draft ?: return
    val offer = state.offer ?: return

    ChoiceTiles(state, onAction, Choices(offer.grounds, draft.recipe.look.ground)) { ground ->
        val edit = SceneEdit.Ground(ground)
        val worn = with(state) { draft.edited(edit) }

        ChoiceTile(stringResource(ground.label), edit, worn.sample())
    }

    EffectTools(offer, state, onAction)
}

@Composable
private fun EffectTools(offer: CardOffer, state: ForgeUiState, onAction: (ForgeAction) -> Unit) {
    val look = state.recipe?.look ?: return

    ToolRows {
        if (offer.shaded) LevelPair(CardLevel.DIM to CardLevel.BLUR, state, onAction)

        if (offer.split) LevelRow(CardLevel.SPLIT, state, onAction)

        if (look.ground == CardGround.MONOCHROME) TintRow(CardTint.GROUND, state, onAction)

        if (look.ground == CardGround.GLOW) {
            SegmentRow(CardGlow.entries, look.glow, { it.label }) { onAction(ForgeAction.Edit(LookEdit.Glow(it))) }
        }
    }
}
