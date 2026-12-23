package com.novelrealm.mobile.feature.appearance.theme

import com.novelrealm.mobile.core.data.preferences.AppTheme
import com.novelrealm.mobile.core.data.preferences.AppThemeChoice
import com.novelrealm.mobile.core.data.preferences.ThemeMode
import com.novelrealm.mobile.core.preference.settings.UiPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.synced.SyncedPreferenceKey
import com.novelrealm.mobile.core.ui.date.CalendarDateFormat
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class AppearanceViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun aChoiceIsKeptByTheStoreTheRootThemeObserves() = runTest {
        val store = newStore()
        val viewModel = AppearanceViewModel(store)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onAction(AppearanceAction.SelectThemeMode(ThemeMode.DARK))
        viewModel.onAction(AppearanceAction.SelectAppTheme(AppTheme.NORD))
        viewModel.onAction(AppearanceAction.SetPureBlack(true))

        val expected = AppearanceUiState(themeMode = ThemeMode.DARK, choice = AppThemeChoice(AppTheme.NORD, true))
        assertEquals(expected, viewModel.uiState.value)
        assertEquals(expected.choice, store.appearance().themeChoice)
        assertEquals(ThemeMode.DARK, store.themeMode.get())
        assertEquals(AppTheme.NORD, store.appTheme.get())
    }

    @Test
    fun theScreenOpensOnTheSavedChoice() = runTest {
        val store = newStore().apply { themeMode.set(ThemeMode.LIGHT) }

        assertEquals(ThemeMode.LIGHT, AppearanceViewModel(store).uiState.value.themeMode)
    }

    @Test
    fun aDateChoiceSurvivesRecreationAndStaysOnThePhone() = runTest {
        val storage = InMemoryPreferenceStore()
        AppearanceViewModel(UiPreferences(storage)).onAction(AppearanceAction.SelectDateFormat(CalendarDateFormat.ISO))

        val reopened = UiPreferences(storage)

        assertEquals(CalendarDateFormat.ISO, AppearanceViewModel(reopened).uiState.value.calendarFormat)
        assertNull(SyncedPreferenceKey.of(CalendarDateFormat.KEY))
    }

    private fun newStore() = UiPreferences(InMemoryPreferenceStore())
}
