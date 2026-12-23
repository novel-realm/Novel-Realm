package com.novelrealm.mobile.app.notify.permission

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.notification.PushStore
import com.novelrealm.mobile.core.data.syncprofile.OpenProfile
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Asks once per session: Android stops showing the request after two refusals, and a request at each start would
 * spend them. The end of the session forgets it, so that the next sign-in asks again.
 *
 * The request waits for [openProfile] to be an account whose screens stay. This ViewModel lives as long as the
 * activity, which starts again after a sign-in.
 */
class NotificationPermissionViewModel(private val pushStore: PushStore, openProfile: OpenProfile) : ViewModel() {

    val uiState: StateFlow<NotificationPermissionUiState> = openProfile.isSettledAccount
        .combine(pushStore.permissionAnswered) { settled, answered ->
            NotificationPermissionUiState(due = settled && !answered)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, NotificationPermissionUiState())

    fun onAction(action: NotificationPermissionAction) {
        when (action) {
            NotificationPermissionAction.Answered -> pushStore.markPermissionAnswered()
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val profiles = appContainer().database.profiles.session

                NotificationPermissionViewModel(appContainer().pushStore,
                    OpenProfile(profiles.filterNotNull().map { it.key }))
            }
        }
    }
}
