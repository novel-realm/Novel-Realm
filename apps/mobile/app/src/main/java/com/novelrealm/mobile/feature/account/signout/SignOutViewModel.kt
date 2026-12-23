package com.novelrealm.mobile.feature.account.signout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.accountdata.LocalAccountData
import com.novelrealm.mobile.core.data.accountdata.SignOut
import com.novelrealm.mobile.core.data.syncstatus.SyncStatusRepository
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The sign-out of plan 2.12: the changes waiting go first, within 5 s. When some remain, the member is told how many,
 * and tries again or signs out anyway; the account's file stays on the phone, so they go at the next sign-in. Removing
 * this phone's data always shows the count first, those the server refused included since they live nowhere else, then
 * erases what the phone keeps of the account once it signed out.
 * The sign-out itself outlives this ViewModel.
 */
class SignOutViewModel(
    private val statusRepository: SyncStatusRepository,
    private val accountData: LocalAccountData,
    private val signOut: SignOut,
) : ViewModel() {

    private var flush: Job? = null

    private val mutableUiState = MutableStateFlow(SignOutUiState())
    val uiState: StateFlow<SignOutUiState> = mutableUiState.asStateFlow()

    fun onAction(action: SignOutAction) {
        when (action) {
            is SignOutAction.Start -> start(action.removeData)
            SignOutAction.Confirm -> confirm()
            SignOutAction.Retry -> start(mutableUiState.value.removeData)
            SignOutAction.Dismiss -> dismiss()
        }
    }

    private fun dismiss() {
        flush?.cancel()
        mutableUiState.update { SignOutUiState() }
    }

    private fun start(removeData: Boolean) {
        if (mutableUiState.value.waiting) return

        mutableUiState.update { SignOutUiState(flushing = true, removeData = removeData) }
        flush = viewModelScope.launch {
            val unsent = statusRepository.flushBeforeSignOut()
            val pending = if (removeData) unsent.waiting + unsent.refused else unsent.waiting
            val alone = accountData.isAlone()
            val asking = removeData || pending > 0

            if (!asking) signOut.start(removeData = false)

            mutableUiState.update {
                it.copy(flushing = false, asking = asking, pending = pending, alone = alone, done = !asking)
            }
        }
    }

    private fun confirm() {
        signOut.start(mutableUiState.value.removeData)
        mutableUiState.update { it.copy(asking = false, done = true) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                SignOutViewModel(container.sync.status, container.accountData, container.signOut)
            }
        }
    }
}
