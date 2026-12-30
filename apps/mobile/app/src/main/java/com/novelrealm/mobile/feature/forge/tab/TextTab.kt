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
import com.novelrealm.mobile.feature.forge.edit.CardTint
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.panel.TintRow
import com.novelrealm.mobile.feature.forge.view.TextPage
import com.novelrealm.mobile.feature.forge.words.DecorPage
import com.novelrealm.mobile.feature.forge.words.MarkPage
import com.novelrealm.mobile.feature.forge.words.PhrasePage
import com.novelrealm.mobile.feature.forge.words.PlacePage
import com.novelrealm.mobile.feature.forge.words.VoicePage

private val TextPage.label: Int get() = when (this) {
    TextPage.VOICE -> R.string.forge_text_voice_label
    TextPage.COLOR -> R.string.forge_color_label
    TextPage.SIZE -> R.string.forge_text_size_label
    TextPage.MARK -> R.string.forge_text_mark_label
    TextPage.DECOR -> R.string.forge_text_decor_label
    TextPage.PHRASE -> R.string.forge_text_phrase_label
}

/** How the words are written, and which ones. */
@Composable
internal fun ColumnScope.TextTab(state: ForgeUiState, onAction: (ForgeAction) -> Unit) {
    val pages = TextPage.entries.map { NrChoice(it, stringResource(it.label)) }

    NrToolChips(NrChoiceGroup(pages, state.view.textPage), { onAction(ForgeAction.Show(state.view.paged(it))) })

    when (state.view.textPage) {
        TextPage.VOICE -> VoicePage(state, onAction)
        TextPage.COLOR -> TintRow(CardTint.LETTERS, state, onAction,
            Modifier.heightIn(min = NrEditorGeometry.roomyColors))
        TextPage.SIZE -> PlacePage(state, onAction)
        TextPage.MARK -> MarkPage(state, onAction)
        TextPage.DECOR -> DecorPage(state, onAction)
        TextPage.PHRASE -> PhrasePage(state, onAction)
    }
}
