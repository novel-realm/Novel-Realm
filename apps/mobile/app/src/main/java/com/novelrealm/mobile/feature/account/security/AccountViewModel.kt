package com.novelrealm.mobile.feature.account.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.AuthProviderType
import com.novelrealm.mobile.core.data.accountdata.LocalAccountData
import com.novelrealm.mobile.core.data.account.UserRepository
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.HTTP_TOO_MANY_REQUESTS
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.error.catalogueText
import com.novelrealm.mobile.core.ui.error.fieldText
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.di.appContainer
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AccountViewModel(
    private val userRepository: UserRepository,
    private val sessionStore: SessionStore,
    private val accountData: LocalAccountData,
) : ViewModel() {

    private val mutableUiState = MutableStateFlow(AccountUiState())
    val uiState: StateFlow<AccountUiState> = mutableUiState.asStateFlow()

    init {
        load()
        viewModelScope.launch {
            val alone = accountData.isAlone()

            mutableUiState.update { it.copy(aloneOnPhone = alone) }
        }
    }

    private fun load() {
        mutableUiState.update { it.copy(loadError = null) }
        viewModelScope.launch {
            when (val result = userRepository.getMe()) {
                is ApiResult.Error -> mutableUiState.update { it.copy(loadError = result) }
                is ApiResult.Success -> mutableUiState.update {
                    it.copy(pseudo = result.data.pseudo, email = result.data.email,
                        isGoogleAccount = result.data.provider == AuthProviderType.GOOGLE)
                }
            }
        }
    }

    fun onAction(action: AccountAction) {
        when (action) {
            is AccountAction.EditPasswordForm -> mutableUiState.update { it.withPasswordForm(action.form) }
            AccountAction.ChangePassword -> changePassword()
            AccountAction.DeleteAccount -> deleteAccount()
            AccountAction.Refresh -> load()
            AccountAction.DismissSuccess -> mutableUiState.update { it.copy(passwordChanged = false) }
            AccountAction.DismissDeleteError -> mutableUiState.update { it.copy(deleteError = null) }
            AccountAction.Logout, AccountAction.LogoutAndRemove, AccountAction.EditProfile -> Unit
        }
    }

    private fun changePassword() {
        if (!mutableUiState.value.canChangePassword) return

        val form = mutableUiState.value.passwordForm
        mutableUiState.update { it.changingPassword() }
        viewModelScope.launch {
            val result = userRepository.changePassword(form.currentPassword, form.newPassword)
            mutableUiState.update { state ->
                when (result) {
                    is ApiResult.Success -> state.passwordChanged()
                    is ApiResult.Error -> state.passwordRefused(result)
                }
            }
        }
    }

    private fun deleteAccount() {
        if (mutableUiState.value.isDeleting) return

        mutableUiState.update { it.copy(isDeleting = true, deleteError = null) }
        viewModelScope.launch {
            val account = sessionStore.account.value

            when (val result = userRepository.deleteAccount()) {
                is ApiResult.Success -> {
                    sessionStore.onAccountDeleted(account)
                    mutableUiState.update { it.copy(isDeleting = false, accountDeleted = true) }
                }
                is ApiResult.Error -> mutableUiState.update {
                    it.copy(isDeleting = false, deleteError = result.accountMessage())
                }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                AccountViewModel(container.userRepository, container.sessionStore, container.accountData)
            }
        }
    }
}

private fun AccountUiState.passwordRefused(error: ApiResult.Error): AccountUiState {
    val current = error.fieldText("currentPassword")
    val updated = error.fieldText("newPassword") ?: when (error.reason) {
        "NEW_PASSWORD_REQUIRED", "PASSWORD_TOO_SHORT", "PASSWORD_TOO_LONG" -> error.toUiText()
        else -> null
    }

    return copy(isChangingPassword = false, newPasswordError = updated,
        passwordError = current ?: if (updated == null) passwordMessage(error) else null)
}

private fun passwordMessage(error: ApiResult.Error): UiText = error.catalogueText() ?: when (error.code) {
    HTTP_FORBIDDEN -> UiText.Resource(R.string.account_password_wrong_current_error)
    HTTP_CONFLICT -> error.message.takeIf(String::isNotBlank)?.let(UiText::Raw)
        ?: UiText.Resource(R.string.account_password_google_error)
    HTTP_BAD_REQUEST -> error.message.takeIf(String::isNotBlank)?.let(UiText::Raw)
        ?: UiText.Plural(R.plurals.account_password_too_short_error, PASSWORD_MIN_LENGTH)
    HTTP_TOO_MANY_REQUESTS -> error.message.takeIf(String::isNotBlank)?.let(UiText::Raw)
        ?: UiText.Resource(R.string.account_password_attempts_error)
    else -> error.accountMessage()
}

internal fun ApiResult.Error.accountMessage(): UiText = toUiText()
