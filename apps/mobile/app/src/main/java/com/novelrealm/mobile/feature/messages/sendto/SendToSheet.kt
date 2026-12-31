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
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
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
import com.novelrealm.mobile.core.designsystem.field.rememberDraftFieldState
import com.novelrealm.mobile.core.designsystem.keyboard.NrFieldFocus
import com.novelrealm.mobile.core.designsystem.keyboard.NrSheetField
import com.novelrealm.mobile.core.designsystem.keyboard.nrFieldFocus
import com.novelrealm.mobile.core.designsystem.keyboard.rememberFieldFocus
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetForm
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetTitle
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetSteps
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerToggle
import com.novelrealm.mobile.core.ui.composer.LengthBudget
import com.novelrealm.mobile.core.ui.sendto.QuoteShareActions
import com.novelrealm.mobile.core.ui.sendto.QuoteShareContent
import com.novelrealm.mobile.core.data.sendto.SendStart
import com.novelrealm.mobile.feature.messages.sharing.CardDisplay
import com.novelrealm.mobile.feature.messages.sharing.MessageAttachment
import com.novelrealm.mobile.feature.messages.sharing.MessageCardNavigation

private const val NOTE_LINES = 3

/** What the sheet shows, whole: it stays as it was while the sheet slides away, once the item is let go. */
internal class SendToView(val state: SendToUiState, val cards: MessageCardNavigation, val share: QuoteShareActions)

/** « Partager » a quote and « Envoyer » are one sheet: a person or the search takes the first on to the second. */
@Composable
internal fun SendToSheet(view: SendToView, onAction: (SendToAction) -> Unit, exit: NrSheetExit) {
    val state = view.state
    val sharing = state.start is SendStart.Destinations
    val title = stringResource(if (sharing) R.string.common_share else R.string.messages_send_label)
    val focus = key(sharing) { rememberFieldFocus(NrSheetField.Search.takeIf { state.start == SendStart.Search }) }

    NrSheet(NrSheetSpec(title, allowPartial = false, titled = false), exit) {
        NrSheetSteps(sharing) { destinations ->
            if (destinations) {
                val faces = remember(state.recents, state.people, state.closed) { state.faces() }

                Column { QuoteShareContent(faces, view.share, exit.close) }
            } else SendForm(view, focus, onAction, exit)
        }
    }
}

@Composable
private fun SendForm(view: SendToView, focus: NrFieldFocus, onAction: (SendToAction) -> Unit,
    exit: NrSheetExit) {
    val state = view.state
    val item = state.item ?: return

    NrSheetForm(header = { NrSheetTitle(stringResource(R.string.messages_send_label), exit) }, footer = {
        if (state.picked.isNotEmpty()) SendFooter(state, focus, onAction)
    }) {
        RecipientGrid(state, focus, onAction) {
            MessageAttachment(item, CardDisplay(view.cards, ratio = 1f), Modifier.padding(horizontal = NrSpace.sm))
        }
    }
}

/** The note, what the people picked will meet, and « Envoyer ». */
@Composable
private fun SendFooter(state: SendToUiState, focus: NrFieldFocus,
    onAction: (SendToAction) -> Unit) {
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
            }, spec, Modifier.weight(1f).padding(vertical = NrSpace.md).nrFieldFocus(focus, NrSheetField.Note))

            val toggle = { onAction(SendToAction.ToggleSpoiler) }
            NrSpoilerToggle(state.spoiler, onToggle = toggle.takeUnless { state.inheritedSpoiler })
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
