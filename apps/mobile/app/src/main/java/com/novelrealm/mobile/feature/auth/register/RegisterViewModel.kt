package com.novelrealm.mobile.feature.auth.register

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.account.AuthRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.auth.form.authError
import com.novelrealm.mobile.feature.auth.form.credentialError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Creates the account, then signs in with the same credentials: the root of the app leaves the sign-in on its own. */
class RegisterViewModel(private val authRepository: AuthRepository) : ViewModel() {

    private val mutableUiState = MutableStateFlow(RegisterUiState())
    val uiState: StateFlow<RegisterUiState> = mutableUiState.asStateFlow()

    fun onAction(action: RegisterAction) {
        when (action) {
            is RegisterAction.Submit -> submit(action)
            is RegisterAction.Edit -> mutableUiState.update { state ->
                if (action.field in state.fieldErrors) {
                    return@update state.copy(fieldErrors = state.fieldErrors - action.field,
                        errorField = state.errorField.takeUnless { it == action.field })
                }

                if (state.error != null && (state.errorField == null || action.field == state.errorField)) {
                    state.clearError()
                } else state
            }
            RegisterAction.OpenLogin, RegisterAction.Back -> mutableUiState.update { it.clearError() }
        }
    }

    private fun submit(form: RegisterAction.Submit) {
        if (mutableUiState.value.isSubmitting) return

        credentialError(form.email, form.password, form.pseudo)?.let { issue ->
            mutableUiState.update { it.failed(issue) }

            return
        }

        mutableUiState.update { it.clearError(submitting = true) }
        viewModelScope.launch {
            val result = authRepository.register(form.pseudo, form.email, form.password)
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
            initializer { RegisterViewModel(appContainer().authRepository) }
        }
    }
}
