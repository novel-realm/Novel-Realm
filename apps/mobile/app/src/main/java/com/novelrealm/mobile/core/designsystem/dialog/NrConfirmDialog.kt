package com.novelrealm.mobile.core.designsystem.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.window.DialogProperties
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.field.NrFieldEvents
import com.novelrealm.mobile.core.designsystem.field.NrFieldModel
import com.novelrealm.mobile.core.designsystem.field.NrTextField
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

/**
 * What a confirmation asks. [enabled] false keeps the confirm button off while the action cannot run, as a deletion
 * the server must carry out while the device is offline. One that is [closable] can be left while it is [busy], since
 * leaving gives up on it. [error] says why the last try failed, and [attempt] tells two tries that failed alike apart.
 */
data class NrConfirmation(val title: String, val message: String, val confirmLabel: String,
    val cancelLabel: String? = null, val destructive: Boolean = false, val requiredText: String? = null,
    val input: TextFieldValue = TextFieldValue(), val busy: Boolean = false, val error: String? = null,
    val enabled: Boolean = true, val field: NrFieldModel? = null, val closable: Boolean = !busy,
    val attempt: Int = 0) {
    private val fieldReady get() = field?.enabled != false && field?.error == null

    internal val canConfirm get() = enabled && !busy && fieldReady &&
        (requiredText == null || input.text == requiredText)
}

/** The answers of a confirmation; [onDismiss], a tap beside it or back, is [onCancel] unless the cancel does more. */
data class NrConfirmEvents(val onConfirm: () -> Unit, val onCancel: () -> Unit,
    val onInput: (TextFieldValue) -> Unit = {}, val onDismiss: () -> Unit = onCancel)

@Composable
fun NrConfirmDialog(prompt: NrConfirmation, events: NrConfirmEvents, modifier: Modifier = Modifier,
    owner: NrAppearance = materialAppearance()) =
    owner.ConfirmationDialog(prompt, events, modifier) {}

@Composable
fun NrConfirmDialog(prompt: NrConfirmation, events: NrConfirmEvents, modifier: Modifier = Modifier,
    customContent: @Composable () -> Unit) =
    materialAppearance().ConfirmationDialog(prompt, events, modifier, customContent)

@Composable
private fun NrAppearance.ConfirmationDialog(prompt: NrConfirmation, events: NrConfirmEvents,
    modifier: Modifier = Modifier, customContent: @Composable () -> Unit) {
    val owner = this
    var sent by remember(prompt.busy, prompt.attempt, prompt.error, prompt.field?.value ?: prompt.input) {
        mutableStateOf(false)
    }

    val submit = {
        if (prompt.canConfirm && !sent) {
            sent = true
            events.onConfirm()
        }
    }

    val focus = remember { FocusRequester() }

    AlertDialog(
        modifier = modifier.semantics { paneTitle = prompt.title },
        onDismissRequest = { if (prompt.closable) events.onDismiss() },
        properties = DialogProperties(dismissOnBackPress = prompt.closable,
            dismissOnClickOutside = prompt.closable),
        title = { NrText(NrTextRole.Subhead, prompt.title) },
        text = {
            SideEffect(Unit) { focus.requestFocus() }
            Column(Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
                if (prompt.message.isNotBlank()) NrText(NrTextRole.Secondary, prompt.message)

                customContent()
                owner.ConfirmationInput(prompt, events.onInput, submit, focus)
            }
        },
        confirmButton = { NrButton(prompt.submitButton(sent), submit, owner = owner) },
        dismissButton = { owner.CancelButton(prompt, events.onCancel, focus) },
    )
}

@Composable
private fun NrAppearance.ConfirmationInput(prompt: NrConfirmation, onInput: (TextFieldValue) -> Unit,
    submit: () -> Unit,
    focus: FocusRequester) {
    val field = prompt.requiredText?.let { token ->
        NrFieldModel(prompt.input, stringResource(R.string.kit_confirm_token_hint, token), error = prompt.error)
    } ?: prompt.field?.let { it.copy(error = it.error ?: prompt.error) }

    if (field != null) {
        NrTextField(field.copy(readOnly = field.readOnly || prompt.busy, imeAction = ImeAction.Done),
            NrFieldEvents(onInput, KeyboardActions(onDone = { submit() })),
            if (field.enabled) Modifier.focusRequester(focus) else Modifier, owner = this@ConfirmationInput)
    } else {
        prompt.error?.let {
            NrText(NrTextRole.Secondary, it, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

@Composable
private fun NrAppearance.CancelButton(prompt: NrConfirmation, cancel: () -> Unit, focus: FocusRequester) {
    val focusInput = prompt.requiredText != null || prompt.field?.enabled == true
    val initial = if (focusInput) Modifier else Modifier.focusRequester(focus)
    val status = if (prompt.closable) NrButtonStatus.Ready else NrButtonStatus.Disabled
    NrButton(NrButtonSpec(prompt.cancelLabel ?: stringResource(R.string.common_cancel), NrButtonKind.Text, status),
        cancel, initial, owner = this@CancelButton)
}

private fun NrConfirmation.submitButton(sent: Boolean): NrButtonSpec {
    val state = when {
        busy -> NrButtonStatus.Loading
        !canConfirm || sent -> NrButtonStatus.Disabled
        else -> NrButtonStatus.Ready
    }

    val kind = if (destructive) NrButtonKind.DestructiveText else NrButtonKind.Text

    return NrButtonSpec(confirmLabel, kind, state)
}
