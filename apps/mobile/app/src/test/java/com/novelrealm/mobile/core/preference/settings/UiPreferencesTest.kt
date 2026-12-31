package com.novelrealm.mobile.core.preference.settings

import com.novelrealm.mobile.core.data.preferences.AppTheme
import com.novelrealm.mobile.core.data.preferences.AppThemeChoice
import com.novelrealm.mobile.core.data.preferences.ThemeMode
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.core.preference.account.AccountPreferenceStore
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.synced.SyncedPreferenceKey
import com.novelrealm.mobile.core.ui.date.CalendarDateFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UiPreferencesTest {

    @Test
    fun storedDatesRecognizeOldNamesAndFallBackToTheSystem() {
        assertEquals(CalendarDateFormat.DAY_FIRST, CalendarDateFormat.fromStoredName("SHORT"))
        assertEquals(CalendarDateFormat.DAY_FIRST, CalendarDateFormat.fromStoredName("NUMERIC"))
        assertEquals(CalendarDateFormat.DAY_MONTH_NAME, CalendarDateFormat.fromStoredName("LONG"))
        assertEquals(CalendarDateFormat.SYSTEM, CalendarDateFormat.fromStoredName("unknown"))
        assertEquals(CalendarDateFormat.entries,
            CalendarDateFormat.entries.map { CalendarDateFormat.fromStoredName(it.name) })
    }

    @Test
    fun theAppearanceFollowsEachOfItsPreferences() = runTest {
        val preferences = UiPreferences(InMemoryPreferenceStore())
        val seen = mutableListOf<AppAppearance>()

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            preferences.appearanceChanges().collect(seen::add)
        }

        preferences.themeMode.set(ThemeMode.DARK)
        preferences.appTheme.set(AppTheme.NORD)
        preferences.themeDarkAmoled.set(true)

        val expected = AppAppearance(ThemeMode.DARK, AppThemeChoice(AppTheme.NORD, true))

        assertEquals(AppAppearance(), seen.first())
        assertEquals(expected, seen.last())
        assertEquals(expected, preferences.appearance())
    }

    @Test
    fun theThemeOfAnotherAccountComesWhole() = runTest {
        val stores = listOf(ProfileKey.Local, ProfileKey.Account(4)).associateWith { InMemoryPreferenceStore() }
        val signedIn = MutableStateFlow<ProfileKey>(ProfileKey.Local)
        val preferences = UiPreferences(AccountPreferenceStore({ signedIn.value }, signedIn, stores::getValue))
        val seen = mutableListOf<AppAppearance>()

        with(UiPreferences(stores.getValue(ProfileKey.Account(4)))) {
            themeMode.set(ThemeMode.DARK)
            appTheme.set(AppTheme.NORD)
            themeDarkAmoled.set(true)
        }

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            preferences.appearanceChanges().collect(seen::add)
        }

        signedIn.value = ProfileKey.Account(4)

        assertEquals(listOf(AppAppearance(), AppAppearance(ThemeMode.DARK,
            AppThemeChoice(AppTheme.NORD, true))), seen)
    }

    @Test
    fun theThemeGoesToTheServerUnderItsIdsAndTheDateFormatDoesNot() {
        val store = InMemoryPreferenceStore()
        val preferences = UiPreferences(store)

        preferences.themeMode.set(ThemeMode.DARK)
        preferences.appTheme.set(AppTheme.NORD)
        preferences.dateFormat.set(CalendarDateFormat.ISO)

        assertEquals(mapOf("themeMode" to ThemeMode.DARK, "appTheme" to AppTheme.NORD),
            store.getAll() - CalendarDateFormat.KEY)
        assertNull(SyncedPreferenceKey.of(CalendarDateFormat.KEY))
    }
}
