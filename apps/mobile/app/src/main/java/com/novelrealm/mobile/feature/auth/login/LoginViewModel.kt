package com.novelrealm.mobile.feature.auth.login

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.account.AuthRepository
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.auth.form.AuthField
import com.novelrealm.mobile.feature.auth.form.authError
import com.novelrealm.mobile.feature.auth.form.credentialError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val EXPIRY_NOTICE = "show-session-expiry"
private const val DELETION_NOTICE = "show-account-deletion"

/**
 * Signs the user in. Whether the user is signed in belongs to the [SessionStore], which the network layer also updates
 * when a token expires: the root of the app observes it and leaves the sign-in screens on its own.
 */
class LoginViewModel(
    private val authRepository: AuthRepository,
    private val sessionStore: SessionStore,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val mutableUiState = MutableStateFlow(LoginUiState(
        sessionExpired = notice(EXPIRY_NOTICE, sessionStore.sessionExpired.value, sessionStore.isAuthenticated.value),
        accountDeleted = notice(DELETION_NOTICE, sessionStore.accountDeleted.value, sessionStore.isAuthenticated.value),
    ))

    val uiState: StateFlow<LoginUiState> = mutableUiState.asStateFlow()

    init {
        val session = sessionStore

        combine(session.sessionExpired, session.accountDeleted, session.isAuthenticated) { expired, deleted, signedIn ->
            notice(EXPIRY_NOTICE, expired, signedIn) to notice(DELETION_NOTICE, deleted, signedIn)
        }
            .onEach { (show, deleted) ->
                savedState[EXPIRY_NOTICE] = show
                savedState[DELETION_NOTICE] = deleted
                mutableUiState.update { it.copy(sessionExpired = show, accountDeleted = deleted) }
            }
            .launchIn(viewModelScope)
    }

    /** A notice the session raised, kept across a recreation of the screen until a session opens. */
    private fun notice(key: String, raised: Boolean, signedIn: Boolean): Boolean =
        !signedIn && (raised || savedState.get<Boolean>(key) == true)

    fun onAction(action: LoginAction) {
        when (action) {
            is LoginAction.Submit -> submit(action.email, action.password)
            is LoginAction.Edit -> mutableUiState.update { state ->
                if (action.field in state.fieldErrors) {
                    return@update state.copy(fieldErrors = state.fieldErrors - action.field,
                        errorField = state.errorField.takeUnless { it == action.field })
                }

                if (state.error != null && (state.errorField != AuthField.Email || action.field == AuthField.Email)) {
                    state.clearError()
                } else state
            }
            LoginAction.OpenRegister, LoginAction.Back -> mutableUiState.update { it.clearError() }
        }
    }

    private fun submit(email: String, password: String) {
        if (mutableUiState.value.isSubmitting) return

        credentialError(email, password)?.let { issue ->
            mutableUiState.update { it.failed(issue) }

            return
        }

        savedState[EXPIRY_NOTICE] = false
        savedState[DELETION_NOTICE] = false
        sessionStore.acknowledgeExpiry()
        mutableUiState.update { it.copy(sessionExpired = false, accountDeleted = false).clearError(submitting = true) }
        viewModelScope.launch {
            val result = authRepository.login(email, password)
            mutableUiState.update { state ->
                when (result) {
                    is ApiResult.Success -> state.clearError()
                    is ApiResult.Error -> state.failed(result.authError())
                }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                LoginViewModel(container.authRepository, container.sessionStore, createSavedStateHandle())
            }
        }
    }
}
