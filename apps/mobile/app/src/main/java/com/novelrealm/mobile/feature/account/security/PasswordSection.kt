package com.novelrealm.mobile.feature.account.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.field.NrFieldEvents
import com.novelrealm.mobile.core.designsystem.field.NrFieldKind
import com.novelrealm.mobile.core.designsystem.field.NrFieldModel
import com.novelrealm.mobile.core.designsystem.field.NrTextField
import com.novelrealm.mobile.core.designsystem.field.rememberDraftFieldState
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.password.ForgottenPasswordRow

@Composable
internal fun PasswordSection(state: AccountUiState, onFormChange: (PasswordForm) -> Unit, onSubmit: () -> Unit,
    modifier: Modifier = Modifier) {
    val form = state.passwordForm
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(NrSpace.lg),
        verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        val current = NrFieldModel(TextFieldValue(form.currentPassword),
            stringResource(R.string.account_password_current_hint), NrFieldKind.Password,
            error = state.passwordError?.resolve(), readOnly = state.isChangingPassword, clearable = false,
            imeAction = ImeAction.Next, autofill = ContentType.Password)
        val updated = current.copy(value = TextFieldValue(form.newPassword),
            label = stringResource(R.string.account_password_new_hint),
            error = state.newPasswordError?.resolve() ?: newPasswordError(form),
            autofill = ContentType.NewPassword)
        val confirmation = updated.copy(value = TextFieldValue(form.confirmation),
            label = stringResource(R.string.account_password_confirm_hint),
            error = stringResource(R.string.account_password_mismatch_message).takeIf { form.isConfirmationMismatched },
            imeAction = ImeAction.Done)
        PasswordField(current, { onFormChange(form.copy(currentPassword = it)) })
        PasswordField(updated, { onFormChange(form.copy(newPassword = it)) })
        PasswordField(confirmation, { onFormChange(form.copy(confirmation = it)) },
            done = { if (state.canChangePassword) onSubmit() })

        val status = when {
            state.isChangingPassword -> NrButtonStatus.Loading
            state.canChangePassword -> NrButtonStatus.Ready
            else -> NrButtonStatus.Disabled
        }

        NrButton(NrButtonSpec(stringResource(R.string.account_password_save_label), state = status), onSubmit,
            Modifier.align(Alignment.End))

        ForgottenPasswordRow()
    }
}

@Composable
private fun newPasswordError(form: PasswordForm): String? = when {
    form.isNewPasswordTooShort ->
        pluralStringResource(R.plurals.account_password_minimum_hint, PASSWORD_MIN_LENGTH, PASSWORD_MIN_LENGTH)
    form.isNewPasswordTooLong -> stringResource(R.string.account_password_maximum_hint)
    else -> null
}

@Composable
private fun PasswordField(model: NrFieldModel, change: (String) -> Unit, done: (() -> Unit)? = null) {
    val field = rememberDraftFieldState(model.value.text)
    val keyboard = if (done == null) KeyboardActions.Default else KeyboardActions(onDone = { done() })

    NrTextField(model.copy(value = field.value), NrFieldEvents({ next -> field.edit(next)?.let(change) }, keyboard))
}
