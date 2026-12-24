package com.novelrealm.mobile.feature.auth.login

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
fun LoginScreen(
    navigation: LoginNavigation,
    modifier: Modifier = Modifier,
    viewModel: LoginViewModel = viewModel(factory = LoginViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LoginContent(
        uiState = uiState,
        onAction = { action ->
            viewModel.onAction(action)

            when (action) {
                LoginAction.OpenRegister -> navigation.onOpenRegister()
                LoginAction.Back -> navigation.onBack()
                is LoginAction.Submit, is LoginAction.Edit -> Unit
            }
        },
        modifier = modifier,
    )
}

@Composable
internal fun LoginContent(
    uiState: LoginUiState,
    onAction: (LoginAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    AuthForm(
        mode = AuthFormMode.Login,
        state = uiState,
        events = AuthFormEvents(
            onSubmit = { _, email, password -> onAction(LoginAction.Submit(email, password)) },
            onEdit = { field -> onAction(LoginAction.Edit(field)) },
            onSwitch = { onAction(LoginAction.OpenRegister) },
            onBack = { onAction(LoginAction.Back) },
        ),
        modifier = modifier,
    )
}

@Preview(showBackground = true)
@Composable
private fun LoginContentPreview() {
    NovelRealmTheme { LoginContent(uiState = LoginUiState(), onAction = {}) }
}
