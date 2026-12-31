package com.novelrealm.mobile.core.preference.reader

import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderPreferencesTest {

    private val store = InMemoryPreferenceStore()
    private val preferences = ReaderPreferences(store)

    @Test
    fun volumeKeysStartOffAndKeepTheirDirectionAcrossReopeningAndDisabling() {
        preferences.update { it.copy(fontSize = 22) }
        assertFalse(preferences.settings().volumeKeys)
        assertFalse(preferences.settings().volumeKeysInverted)

        preferences.update { it.copy(volumeKeys = true, volumeKeysInverted = true) }
        assertTrue(ReaderPreferences(store).settings().volumeKeys)

        preferences.update { it.copy(volumeKeys = false) }
        assertEquals(ReaderSettings(fontSize = 22, volumeKeysInverted = true), ReaderPreferences(store).settings())
        assertEquals(setOf("reader.fontSize", "reader_volume_keys", "reader_volume_keys_inverted"), store.getAll().keys)
    }

    @Test
    fun anUpdateWritesOnlyTheSettingsItChanged() {
        preferences.update { it.copy(margin = 30, theme = ReaderTheme.SEPIA) }

        assertEquals(ReaderSettings(margin = 30, theme = ReaderTheme.SEPIA), preferences.settings())
        assertTrue(preferences.margin.isSet())
        assertTrue(preferences.theme.isSet())
        assertFalse(preferences.fontSize.isSet())
        assertEquals(setOf("reader.margin", "reader.themeId"), store.getAll().keys)
    }

    @Test
    fun aValueOutOfItsRangeFromAnotherDeviceIsHeldWithinIt() {
        preferences.fontSize.set(99)
        preferences.lineHeight.set(0.1f)
        preferences.margin.set(-5)

        val settings = preferences.settings()

        assertEquals(30, settings.fontSize)
        assertEquals(1.3f, settings.lineHeight)
        assertEquals(0, settings.margin)
    }

    @Test
    fun theSettingsFollowEachChangeOfOneOfThem() = runTest {
        val seen = mutableListOf<ReaderSettings>()

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            preferences.settingsChanges().collect(seen::add)
        }

        preferences.justify.set(true)
        preferences.set(ReaderSettings.DEFAULT)

        assertEquals(listOf(ReaderSettings.DEFAULT, ReaderSettings(justify = true), ReaderSettings.DEFAULT), seen)
    }
}
