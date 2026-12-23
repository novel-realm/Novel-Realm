package com.novelrealm.mobile.app.notify.permission

import com.novelrealm.mobile.core.data.notification.PushStore
import com.novelrealm.mobile.core.data.syncprofile.OpenProfile
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private val account = ProfileKey.Account(7)

class NotificationPermissionViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val storage = InMemorySharedPreferences()
    private val store = PushStore(storage)

    @Test
    fun theRequestIsDueUntilItsAnswerThenOncePerSession() {
        val viewModel = NotificationPermissionViewModel(store, OpenProfile(MutableStateFlow(account)))
        assertTrue(viewModel.uiState.value.due)

        viewModel.onAction(NotificationPermissionAction.Answered)
        assertFalse(viewModel.uiState.value.due)

        store.clear()
        assertTrue(viewModel.uiState.value.due)
    }

    @Test
    fun aSignInWaitsForTheActivityThatShowsTheAccount() {
        val profile = MutableStateFlow<ProfileKey>(ProfileKey.Local)
        val signedOutScreens = NotificationPermissionViewModel(store, OpenProfile(profile))

        profile.value = account

        val accountScreens = NotificationPermissionViewModel(store, OpenProfile(profile))

        assertEquals(listOf(false, true), listOf(signedOutScreens, accountScreens).map { it.uiState.value.due })
    }

    @Test
    fun aMemberWhoseRequestWasLostIsAskedAgain() {
        storage.edit().putBoolean("permission_asked", true).apply()

        val viewModel = NotificationPermissionViewModel(PushStore(storage), OpenProfile(MutableStateFlow(account)))

        assertTrue(viewModel.uiState.value.due)
    }
}
