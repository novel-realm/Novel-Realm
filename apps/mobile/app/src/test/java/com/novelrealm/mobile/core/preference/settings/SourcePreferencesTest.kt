package com.novelrealm.mobile.core.preference.settings

import com.novelrealm.mobile.core.data.migration.settings.MigrationFlag
import com.novelrealm.mobile.core.data.source.sources.SourceLanguages
import com.novelrealm.mobile.core.preference.library.LibraryDisplayMode
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.store.Preference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SourcePreferencesTest {

    private val store = InMemoryPreferenceStore()
    private val preferences = SourcePreferences(store, deviceLanguage = "fr")

    @Test
    fun explorerStartsOnTheSitesOfSeveralLanguagesEnglishAndTheLanguageOfThePhone() {
        assertEquals(setOf(SourceLanguages.MULTI, "en", "fr"), preferences.enabledLanguages.get())
        assertEquals(LibraryDisplayMode.CompactGrid, preferences.sourceDisplayMode.get())
        assertEquals(-1L, preferences.lastUsedSource.get())
    }

    @Test
    fun anExtensionIsRememberedByNameAndLanguageOnlyWhenTheyChange() {
        assertNull(preferences.extensionStub("lumiere"))

        preferences.rememberExtension("lumiere", "Lumière", "fr")
        preferences.rememberExtension("lumiere", "Lumière", "fr")

        assertEquals(ExtensionStub("lumiere", "Lumière", "fr"), preferences.extensionStub("lumiere"))
        assertEquals(setOf(Preference.appStateKey("extension_stub_lumiere")), store.getAll().keys)
    }

    @Test
    fun theDataAMigrationCarriesAreKeptAsMihonsBits() {
        assertEquals(MigrationFlag.entries.toSet(), preferences.migrationFlags.get())

        preferences.migrationFlags.set(setOf(MigrationFlag.Categories))

        assertEquals(setOf(MigrationFlag.Categories), preferences.migrationFlags.get())
        assertEquals(0b101011, MigrationFlag.toBit(MigrationFlag.entries.toSet()))
        assertEquals(setOf(MigrationFlag.Chapters), MigrationFlag.fromBit(0b00001))
    }
}
