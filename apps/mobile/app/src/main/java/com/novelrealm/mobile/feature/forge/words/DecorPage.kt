package com.novelrealm.mobile.feature.forge.words

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.feature.forge.edit.CardTint
import com.novelrealm.mobile.feature.forge.edit.LookEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.panel.ChoiceTile
import com.novelrealm.mobile.feature.forge.panel.ChoiceTiles
import com.novelrealm.mobile.feature.forge.panel.Choices
import com.novelrealm.mobile.feature.forge.panel.TintRow
import com.novelrealm.mobile.feature.forge.tile.TileCard
import com.novelrealm.mobile.feature.forge.tile.sample

private val CardDecor.label: Int get() = when (this) {
    CardDecor.NONE -> R.string.common_none
    CardDecor.PAGE -> R.string.forge_decor_page_label
    CardDecor.DROP_CAP -> R.string.forge_decor_drop_cap_label
    CardDecor.RULE -> R.string.forge_decor_rule_label
    CardDecor.STRIPS -> R.string.forge_decor_strips_label
    CardDecor.RELIC -> R.string.forge_decor_relic_label
    CardDecor.GLASS -> R.string.forge_decor_glass_label
    CardDecor.INK -> R.string.forge_decor_ink_label
}

/** What stands around or behind the words. */
@Composable
internal fun ColumnScope.DecorPage(state: ForgeUiState, onAction: (ForgeAction) -> Unit) {
    val draft = state.work?.draft ?: return
    val offer = state.offer ?: return

    ChoiceTiles(state, onAction, Choices(offer.decors, draft.recipe.look.decor)) { decor ->
        val mode = if (decor == CardDecor.DROP_CAP) CardMode.FULL else CardMode.TILE

        ChoiceTile(stringResource(decor.label), LookEdit.Decor(decor), TileCard(draft.sample(decor), mode))
    }

    if (offer.accented) TintRow(CardTint.DECOR, state, onAction)
}
