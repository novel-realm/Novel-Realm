package com.novelrealm.mobile.feature.forge.words

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import com.novelrealm.mobile.core.designsystem.chip.NrTogglePill
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.tile.NrFontSampleSize
import com.novelrealm.mobile.core.designsystem.tile.NrFontTile
import com.novelrealm.mobile.core.designsystem.tile.NrFontTiles
import com.novelrealm.mobile.core.designsystem.toolpanel.NrToolSwitches
import com.novelrealm.mobile.feature.forge.edit.CardFace
import com.novelrealm.mobile.feature.forge.edit.LookEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState

/** A voice on its tile: its name, and the size at which it looks as large as the others. */
private data class VoiceTile(val label: Int, val size: TextUnit)

private val CardVoice.tile: VoiceTile get() = when (this) {
    CardVoice.ROMAN -> VoiceTile(R.string.forge_voice_roman_label, NrFontSampleSize.text)
    CardVoice.TENDER -> VoiceTile(R.string.forge_voice_tender_label, NrFontSampleSize.text)
    CardVoice.ELEGANT -> VoiceTile(R.string.forge_voice_elegant_label, NrFontSampleSize.condensed)
    CardVoice.MODERN -> VoiceTile(R.string.forge_voice_modern_label, NrFontSampleSize.text)
    CardVoice.POSTER -> VoiceTile(R.string.forge_voice_poster_label, NrFontSampleSize.poster)
    CardVoice.EPIC -> VoiceTile(R.string.forge_voice_epic_label, NrFontSampleSize.display)
    CardVoice.SYSTEM -> VoiceTile(R.string.forge_voice_system_label, NrFontSampleSize.technical)
    CardVoice.HANDWRITTEN -> VoiceTile(R.string.forge_voice_handwritten_label, NrFontSampleSize.script)
}

private val CardFace.label: Int get() = when (this) {
    CardFace.BOLD -> R.string.forge_face_bold_label
    CardFace.ITALIC -> R.string.forge_face_italic_label
    CardFace.CAPITALS -> R.string.forge_face_capitals_label
}

/** The voices that have the letters of the sentence, and what they are written in. */
@Composable
internal fun ColumnScope.VoicePage(state: ForgeUiState, onAction: (ForgeAction) -> Unit) {
    val look = state.recipe?.look ?: return
    val fonts = state.stage.card?.pictures?.fonts ?: return
    val voices = state.limits.voices
    val tiles = voices.map { voice ->
        val tile = voice.tile
        val face = remember(fonts, voice) { fonts.sample(voice) }

        NrFontTile(stringResource(tile.label), TextStyle(fontSize = tile.size, fontFamily = FontFamily(face)))
    }

    NrFontTiles(tiles, voices.indexOf(look.voice).takeIf { it >= 0 },
        { onAction(ForgeAction.Edit(LookEdit.Voice(voices[it]))) })
    NrToolSwitches(CardFace.entries.map { NrTogglePill(stringResource(it.label), it.of(look)) },
        { onAction(ForgeAction.Edit(LookEdit.Face(CardFace.entries[it]))) }, Modifier.padding(horizontal = NrSpace.lg))
}
