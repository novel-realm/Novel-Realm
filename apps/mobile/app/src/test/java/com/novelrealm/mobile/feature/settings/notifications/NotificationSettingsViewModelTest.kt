package com.novelrealm.mobile.feature.settings.notifications

import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.synced.SyncedPreferenceKey
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NotificationSettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val store = InMemoryPreferenceStore()

    @Test
    fun libraryTitlesStayHiddenOnThisDeviceAfterReopeningSettings() = runTest {
        val model = NotificationSettingsViewModel(LibraryPreferences(store))

        assertFalse(model.uiState.value.hideLibraryTitles)

        model.onAction(NotificationSettingsAction.HideLibraryTitles(true))

        val reopened = NotificationSettingsViewModel(LibraryPreferences(store))

        assertTrue(reopened.uiState.value.hideLibraryTitles)
        assertTrue(store.getAll().keys.none { it in SyncedPreferenceKey.keys })
    }

    @Test
    fun aChangeMadeElsewhereShowsInTheOpenSettings() = runTest {
        val library = LibraryPreferences(store)
        val model = NotificationSettingsViewModel(library)

        backgroundScope.launch { model.uiState.collect {} }
        model.onAction(NotificationSettingsAction.HideLibraryTitles(true))
        runCurrent()
        assertTrue(model.uiState.value.hideLibraryTitles)

        library.hideLibraryNotificationTitles.set(false)
        runCurrent()

        assertFalse(model.uiState.value.hideLibraryTitles)
    }
}
