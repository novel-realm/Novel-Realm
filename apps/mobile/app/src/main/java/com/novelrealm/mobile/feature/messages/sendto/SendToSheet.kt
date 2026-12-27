package com.novelrealm.mobile.feature.messages.sendto

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messageoutbox.MESSAGE_LIMIT
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.field.NrInlineField
import com.novelrealm.mobile.core.designsystem.field.NrInlineFieldSpec
import com.novelrealm.mobile.core.designsystem.field.NrInlineKind
import com.novelrealm.mobile.core.designsystem.field.NrSearchEvents
import com.novelrealm.mobile.core.designsystem.field.NrSearchField
import com.novelrealm.mobile.core.designsystem.field.rememberDraftFieldState
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerToggle
import com.novelrealm.mobile.feature.messages.sharing.CardDisplay
import com.novelrealm.mobile.feature.messages.sharing.MessageAttachment
import com.novelrealm.mobile.feature.messages.sharing.MessageCardNavigation
import com.novelrealm.mobile.core.ui.composer.LengthBudget

private const val NOTE_LINES = 3

@Composable
internal fun SendToSheet(state: SendToUiState, cards: MessageCardNavigation, onAction: (SendToAction) -> Unit,
    onDismiss: () -> Unit) {
    val item = state.item ?: return
    val sendLabel = stringResource(R.string.messages_send_label)

    NrSheet(NrSheetSpec(sendLabel, initiallyExpanded = true, allowPartial = false), onDismiss) {
        RecipientGrid(state, onAction, Modifier.weight(1f, fill = false)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = NrSpace.sm),
                verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
                MessageAttachment(item, CardDisplay(cards))
                RecipientSearch(state.query) { onAction(SendToAction.Search(it)) }
            }
        }

        if (state.picked.isNotEmpty()) SendFooter(state, onAction)
    }
}

@Composable
private fun RecipientSearch(query: String, search: (String) -> Unit) {
    val field = rememberDraftFieldState(query)

    NrSearchField(field.value, NrSearchEvents(
        stringResource(R.string.messages_mailbox_search_description),
        { field.edit(it)?.let(search) }),
        Modifier.fillMaxWidth())
}

/** The note, what the people picked will meet, and « Envoyer ». */
@Composable
private fun SendFooter(state: SendToUiState, onAction: (SendToAction) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val note = rememberDraftFieldState(state.note)
    val reachLine = state.reachLine()?.resolve()
    val failureLine = state.failureLine()?.resolve()
    val status = when {
        state.sending -> NrButtonStatus.Loading
        state.canSend -> NrButtonStatus.Ready
        else -> NrButtonStatus.Disabled
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = NrSpace.lg, vertical = NrSpace.sm),
        verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        val hint = stringResource(R.string.messages_send_note_hint)
        val spec = NrInlineFieldSpec(hint, NrInlineKind.Message(NOTE_LINES, !state.sending))

        Row(Modifier.fillMaxWidth().border(NrLayout.hairline, colors.outline, NrShape.large)
            .padding(start = NrLayout.resultPadding, top = NrSpace.hair, bottom = NrSpace.hair),
            verticalAlignment = Alignment.CenterVertically) {
            NrInlineField(note.value, { edited ->
                note.edit(edited)?.let { onAction(SendToAction.Note(it)) }
            }, spec, Modifier.weight(1f).padding(vertical = NrSpace.md))

            NrSpoilerToggle(state.spoiler) { onAction(SendToAction.ToggleSpoiler) }
        }

        LengthBudget(state.note.codePointCount(0, state.note.length), MESSAGE_LIMIT, Modifier.align(Alignment.End))

        reachLine?.let { NrText(NrTextRole.Detail, it, options = NrTextOptions(color = colors.onSurfaceVariant)) }

        if (failureLine != null) {
            NrText(NrTextRole.Detail, failureLine, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                NrTextOptions(color = colors.error))
        }

        NrButton(NrButtonSpec(state.buttonLabel().resolve(), state = status), { onAction(SendToAction.Send) },
            Modifier.fillMaxWidth().heightIn(min = NrSize.touch))
    }
}
