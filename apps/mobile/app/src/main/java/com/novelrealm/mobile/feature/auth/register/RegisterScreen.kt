package com.novelrealm.mobile.feature.auth.register

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.feature.auth.form.AuthForm
import com.novelrealm.mobile.feature.auth.form.AuthFormEvents
import com.novelrealm.mobile.feature.auth.form.AuthFormMode

@Composable
fun RegisterScreen(
    navigation: RegisterNavigation,
    modifier: Modifier = Modifier,
    viewModel: RegisterViewModel = viewModel(factory = RegisterViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    RegisterContent(
        uiState = uiState,
        onAction = { action ->
            viewModel.onAction(action)

            when (action) {
                RegisterAction.OpenLogin -> navigation.onOpenLogin()
                RegisterAction.Back -> navigation.onBack()
                is RegisterAction.Submit, is RegisterAction.Edit -> Unit
            }
        },
        modifier = modifier,
    )
}

@Composable
internal fun RegisterContent(
    uiState: RegisterUiState,
    onAction: (RegisterAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    AuthForm(
        mode = AuthFormMode.Register,
        state = uiState,
        events = AuthFormEvents(
            onSubmit = { pseudo, email, password -> onAction(RegisterAction.Submit(pseudo, email, password)) },
            onEdit = { field -> onAction(RegisterAction.Edit(field)) },
            onSwitch = { onAction(RegisterAction.OpenLogin) },
            onBack = { onAction(RegisterAction.Back) },
        ),
        modifier = modifier,
    )
}

@Preview(showBackground = true)
@Composable
private fun RegisterContentPreview() {
    NovelRealmTheme { RegisterContent(uiState = RegisterUiState(), onAction = {}) }
}
