package com.novelrealm.mobile.feature.auth.form

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import com.novelrealm.mobile.core.designsystem.field.NrFieldEvents
import com.novelrealm.mobile.core.designsystem.field.NrFieldKind
import com.novelrealm.mobile.core.designsystem.field.NrFieldModel
import com.novelrealm.mobile.core.designsystem.field.NrTextField
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.resolve

@Composable
internal fun AuthForm(
    mode: AuthFormMode,
    state: AuthFormState,
    events: AuthFormEvents,
    modifier: Modifier = Modifier,
) {
    val registering = mode == AuthFormMode.Register
    val pseudo = rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val email = rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val password = remember { mutableStateOf(TextFieldValue()) }
    val focus = remember { AuthField.entries.associateWith { FocusRequester() } }
    val send = {
        if (!state.isSubmitting) events.onSubmit(pseudo.value.text, email.value.text, password.value.text)
    }

    val username = if (registering) ContentType.NewUsername else ContentType.Username
    val passwordType = if (registering) ContentType.NewPassword else ContentType.Password
    val notice = state.authNotice()
    AuthFieldFocus(mode, state, focus)
    BackHandler { if (!state.isSubmitting) events.onBack() }

    val emailField: @Composable () -> Unit = {
        CredentialField(
            NrFieldModel(email.value, stringResource(AuthField.Email.label), NrFieldKind.Email,
                error = state.errorAt(AuthField.Email)?.resolve(), imeAction = ImeAction.Next, clearable = false,
                autofill = ContentType.EmailAddress + username),
            NrFieldEvents(email.updateField(AuthField.Email, events),
                KeyboardActions(onNext = { focus.getValue(AuthField.Password).requestFocus() })),
            focus.getValue(AuthField.Email),
        )
    }

    val passwordField: @Composable () -> Unit = {
        CredentialField(
            NrFieldModel(password.value, stringResource(mode.passwordLabel), NrFieldKind.Password,
                error = state.errorAt(AuthField.Password)?.resolve(), imeAction = ImeAction.Send, clearable = false,
                autofill = passwordType),
            NrFieldEvents(password.updateField(AuthField.Password, events), KeyboardActions(onSend = { send() })),
            focus.getValue(AuthField.Password),
        )
    }

    // First, never under the password: that is where a form asks to type it again, and every member reads a pseudo.
    val pseudoField: @Composable () -> Unit = {
        CredentialField(
            NrFieldModel(pseudo.value, stringResource(AuthField.Pseudo.label),
                error = state.errorAt(AuthField.Pseudo)?.resolve(), imeAction = ImeAction.Next, clearable = false),
            NrFieldEvents(pseudo.updateField(AuthField.Pseudo, events),
                KeyboardActions(onNext = { focus.getValue(AuthField.Email).requestFocus() })),
            focus.getValue(AuthField.Pseudo),
        )
    }

    AuthLayout(AuthFrame(
        stringResource(mode.title),
        bar = { AuthBar(mode, enabled = !state.isSubmitting, events.onBack, events.onSwitch) },
        action = { AuthAction(mode, notice, state.isSubmitting, send) },
    ), modifier) {
        if (registering) pseudoField()
        emailField()
        passwordField()

        if (!registering) AuthHelp()
    }
}

@Composable
private fun AuthFormState.authNotice(): AuthNotice? {
    val formError = errorAt(null)

    return when {
        formError != null -> AuthNotice(formError.resolve(), error = true)
        showsExpiryNotice -> AuthNotice(stringResource(expiryNotice), error = false)
        else -> null
    }
}

/** The form opens with the keyboard, on its first field, and a refusal goes to the field it concerns. */
@Composable
private fun AuthFieldFocus(mode: AuthFormMode, state: AuthFormState, focus: Map<AuthField, FocusRequester>) {
    var opened by rememberSaveable { mutableStateOf(false) }

    SideEffect(mode) {
        if (!opened) focus.getValue(mode.firstField).requestFocus()
        opened = true
    }

    SideEffect(state.error, state.errorField) {
        state.errorField?.let { focus.getValue(it).requestFocus() }
    }
}

/** Keeps the line of its message free under it, so that a refusal moves nothing of the form. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CredentialField(model: NrFieldModel, events: NrFieldEvents, focus: FocusRequester) {
    val reveal = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }

    LaunchedEffect(focused, model.error) {
        if (focused) reveal.bringIntoView()
    }

    val message = with(LocalDensity.current) { MaterialTheme.typography.bodySmall.lineHeight.toDp() }

    Box(Modifier.heightIn(min = NrSpace.sm + NrSize.field + NrSpace.xs + message)) {
        NrTextField(model, events, Modifier.bringIntoViewRequester(reveal).onFocusChanged { focused = it.hasFocus }
            .focusRequester(focus))
    }
}

private fun AuthFormState.errorAt(field: AuthField?) = fieldErrors[field] ?: error.takeIf { errorField == field }

private fun MutableState<TextFieldValue>.updateField(
    field: AuthField, events: AuthFormEvents,
): (TextFieldValue) -> Unit = { next ->
    if (next.text != value.text) events.onEdit(field)
    value = next
}
