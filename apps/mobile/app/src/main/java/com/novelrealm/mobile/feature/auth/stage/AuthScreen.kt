package com.novelrealm.mobile.feature.auth.stage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.feature.auth.login.LoginNavigation
import com.novelrealm.mobile.feature.auth.login.LoginScreen
import com.novelrealm.mobile.feature.auth.login.LoginViewModel
import com.novelrealm.mobile.feature.auth.register.RegisterNavigation
import com.novelrealm.mobile.feature.auth.register.RegisterScreen

/** Opens on the brand, or on the sign-in when the last session ended without a sign-out: the sign-in says why. */
@Composable
fun AuthScreen(modifier: Modifier = Modifier, login: LoginViewModel = viewModel(factory = LoginViewModel.Factory)) {
    val session by login.uiState.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(if (session.sessionExpired) AuthPage.SignIn else AuthPage.Brand) }
    var told by rememberSaveable { mutableStateOf(session.sessionExpired) }

    SideEffect(session.sessionExpired) {
        if (session.sessionExpired && !told) page = AuthPage.SignIn
        told = session.sessionExpired
    }

    AuthStage(page, modifier) { shown ->
        when (shown) {
            AuthPage.Brand -> AuthBrandPage(onOpen = { page = it })
            AuthPage.SignIn -> LoginScreen(LoginNavigation(
                onOpenRegister = { page = AuthPage.SignUp }, onBack = { page = AuthPage.Brand }))
            AuthPage.SignUp -> RegisterScreen(RegisterNavigation(
                onOpenLogin = { page = AuthPage.SignIn }, onBack = { page = AuthPage.Brand }))
        }
    }
}
