package com.novelrealm.mobile.feature.auth.form

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.field.NrFieldEvents
import com.novelrealm.mobile.core.designsystem.field.NrFieldKind
import com.novelrealm.mobile.core.designsystem.field.NrFieldModel
import com.novelrealm.mobile.core.designsystem.field.NrTextField
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.password.ForgottenPasswordRow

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

    val complete = mode.isFilled(pseudo.value.text, email.value.text, password.value.text)
    val username = if (registering) ContentType.NewUsername else ContentType.Username
    val passwordType = if (registering) ContentType.NewPassword else ContentType.Password
    val notice = state.authNotice()
    AuthFieldFocus(state, focus)

    val emailField: @Composable () -> Unit = {
        CredentialField(
            NrFieldModel(email.value, stringResource(AuthField.Email.label), NrFieldKind.Email,
                error = state.errorAt(AuthField.Email)?.resolve(),
                enabled = !state.isSubmitting, imeAction = ImeAction.Next, clearable = false,
                autofill = ContentType.EmailAddress + username),
            NrFieldEvents(email.updateField(AuthField.Email, events),
                KeyboardActions(onNext = { focus.getValue(AuthField.Password).requestFocus() })),
            focus.getValue(AuthField.Email),
        )
    }

    val passwordField: @Composable () -> Unit = {
        val actions = if (registering) {
            KeyboardActions(onNext = { focus.getValue(AuthField.Pseudo).requestFocus() })
        } else {
            KeyboardActions(onSend = { send() })
        }

        CredentialField(
            NrFieldModel(password.value, stringResource(mode.passwordLabel), NrFieldKind.Password,
                error = state.errorAt(AuthField.Password)?.resolve(), enabled = !state.isSubmitting,
                imeAction = if (registering) ImeAction.Next else ImeAction.Send, clearable = false,
                autofill = passwordType),
            NrFieldEvents(password.updateField(AuthField.Password, events), actions),
            focus.getValue(AuthField.Password),
        )
    }

    // The sign-up asks its pseudo last, under the fields both forms share, so that these stay in place between them.
    val pseudoField: @Composable () -> Unit = {
        CredentialField(
            NrFieldModel(pseudo.value, stringResource(AuthField.Pseudo.label),
                error = state.errorAt(AuthField.Pseudo)?.resolve(),
                enabled = !state.isSubmitting, imeAction = ImeAction.Send, clearable = false),
            NrFieldEvents(pseudo.updateField(AuthField.Pseudo, events), KeyboardActions(onSend = { send() })),
            focus.getValue(AuthField.Pseudo),
        )
    }

    AuthLayout(AuthSlots(
        fields = {
            emailField()
            passwordField()
        },
        extra = pseudoField.takeIf { registering },
        help = { SignInHelp(mode) },
        action = { AuthAction(mode, notice, submitStatus(state.isSubmitting, complete), send) },
        switch = { AuthSwitch(mode, enabled = !state.isSubmitting, events.onSwitch) },
    ), modifier)
}

@Composable
private fun SignInHelp(mode: AuthFormMode) {
    if (mode == AuthFormMode.Login) ForgottenPasswordRow()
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

// The button only waits for every field: a tap then says what credentialError refuses, under the field it concerns.
private fun AuthFormMode.isFilled(pseudo: String, email: String, password: String) =
    email.isNotBlank() && password.isNotBlank() && (this != AuthFormMode.Register || pseudo.isNotBlank())

@Composable
private fun AuthFieldFocus(state: AuthFormState, focus: Map<AuthField, FocusRequester>) {
    val keyboard = LocalSoftwareKeyboardController.current

    SideEffect(state.error, state.errorField) {
        state.errorField?.let { focus.getValue(it).requestFocus() }
    }

    SideEffect(state.isSubmitting) {
        if (state.isSubmitting) keyboard?.hide()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CredentialField(model: NrFieldModel, events: NrFieldEvents, focus: FocusRequester) {
    val reveal = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val keyboardHeight = WindowInsets.ime.getBottom(LocalDensity.current)

    LaunchedEffect(focused, keyboardHeight, model.error) {
        if (focused) reveal.bringIntoView()
    }

    NrTextField(model, events, Modifier.bringIntoViewRequester(reveal).onFocusChanged { focused = it.hasFocus }
        .focusRequester(focus))
}

private fun AuthFormState.errorAt(field: AuthField?) = fieldErrors[field] ?: error.takeIf { errorField == field }

private fun MutableState<TextFieldValue>.updateField(
    field: AuthField, events: AuthFormEvents,
): (TextFieldValue) -> Unit = { next ->
    if (next.text != value.text) events.onEdit(field)
    value = next
}

private fun submitStatus(busy: Boolean, complete: Boolean): NrButtonStatus = when {
    busy -> NrButtonStatus.Loading
    complete -> NrButtonStatus.Ready
    else -> NrButtonStatus.Disabled
}
