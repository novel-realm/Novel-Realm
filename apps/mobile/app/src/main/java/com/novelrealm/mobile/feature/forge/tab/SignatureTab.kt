package com.novelrealm.mobile.feature.forge.tab

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.recipe.CardCredits
import com.novelrealm.mobile.core.data.card.recipe.CardSignature
import com.novelrealm.mobile.core.designsystem.chip.NrTogglePill
import com.novelrealm.mobile.core.designsystem.chip.NrToolToggles
import com.novelrealm.mobile.core.designsystem.editor.NrEditorGeometry
import com.novelrealm.mobile.core.designsystem.field.NrInlineFieldSpec
import com.novelrealm.mobile.core.designsystem.field.NrInlineKind
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.tile.NrTile
import com.novelrealm.mobile.core.designsystem.tile.NrTileEvents
import com.novelrealm.mobile.core.designsystem.tile.NrTileRow
import com.novelrealm.mobile.core.designsystem.tile.NrTileRowSpec
import com.novelrealm.mobile.core.designsystem.tile.NrTileSize
import com.novelrealm.mobile.core.designsystem.tile.NrTileSpec
import com.novelrealm.mobile.core.designsystem.toolpanel.NrNoteField
import com.novelrealm.mobile.feature.forge.edit.CreditLine
import com.novelrealm.mobile.feature.forge.edit.LookEdit
import com.novelrealm.mobile.feature.forge.edit.WordEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.tile.SignatureScheme

private val CreditLine.label: Int get() = when (this) {
    CreditLine.TITLE -> R.string.forge_credit_title_label
    CreditLine.CHAPTER -> R.string.forge_credit_chapter_label
    CreditLine.AUTHOR -> R.string.forge_credit_author_label
    CreditLine.READER -> R.string.forge_credit_reader_label
}

private val CardSignature.label: Int get() = when (this) {
    CardSignature.LEFT -> R.string.forge_signature_left_label
    CardSignature.CENTER -> R.string.forge_signature_center_label
    CardSignature.ENDS -> R.string.forge_signature_ends_label
    CardSignature.UNDER -> R.string.forge_signature_under_label
    CardSignature.SEAL -> R.string.forge_signature_seal_label
    CardSignature.NONE -> R.string.forge_signature_none_label
}

/** What the card says of its book and of its author, where, and a word of their own. */
@Composable
internal fun ColumnScope.SignatureTab(state: ForgeUiState, onAction: (ForgeAction) -> Unit) {
    val recipe = state.recipe ?: return
    val ground = state.stage.card?.sheet?.colors?.ground
    val places = NrTileRowSpec(CardSignature.entries, { it }, chosen = recipe.look.signature.ordinal)
    val lines = CreditLine.entries.map { NrTogglePill(stringResource(it.label), it.of(recipe.credits)) }

    NrToolToggles(lines, { onAction(ForgeAction.Edit(WordEdit.Credit(CreditLine.entries[it]))) })
    NrTileRow(places) { signature, place ->
        NrTile(NrTileSpec(stringResource(signature.label), NrTileSize.signature, signature == recipe.look.signature),
            NrTileEvents({ onAction(ForgeAction.Edit(LookEdit.Signature(signature))) }), place) {
            ground?.let { SignatureScheme(signature, it) }
        }
    }

    val note = NrInlineFieldSpec(stringResource(R.string.forge_note_hint), NrInlineKind.Line,
        maxLength = CardCredits.MAX_NOTE)

    NrNoteField(recipe.credits.note, { onAction(ForgeAction.Edit(WordEdit.Note(it))) }, note,
        Modifier.padding(start = NrSpace.lg, top = NrEditorGeometry.rowGap, end = NrSpace.lg))
}
