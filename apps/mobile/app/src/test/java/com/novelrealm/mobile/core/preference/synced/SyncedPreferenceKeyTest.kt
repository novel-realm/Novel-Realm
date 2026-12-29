package com.novelrealm.mobile.core.preference.synced

import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.reader.ReaderPreferences
import com.novelrealm.mobile.core.preference.settings.BasePreferences
import com.novelrealm.mobile.core.preference.settings.DownloadPreferences
import com.novelrealm.mobile.core.preference.settings.NetworkPreferences
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.settings.UiPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.store.Preference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Decision D10 of the local-first plan, under the names the server keeps in `member_preference`. The accent, which only
// tinted a default theme the app no longer has, left the list.
private val D10_KEYS = mapOf(
    "themeMode" to SyncedPreferenceKey.Kind.STRING,
    "appTheme" to SyncedPreferenceKey.Kind.STRING,
    "pureBlack" to SyncedPreferenceKey.Kind.BOOLEAN,
    "reader.themeId" to SyncedPreferenceKey.Kind.STRING,
    "reader.fontId" to SyncedPreferenceKey.Kind.STRING,
    "reader.fontSize" to SyncedPreferenceKey.Kind.INT,
    "reader.lineHeight" to SyncedPreferenceKey.Kind.FLOAT,
    "reader.paragraphGap" to SyncedPreferenceKey.Kind.FLOAT,
    "reader.justify" to SyncedPreferenceKey.Kind.BOOLEAN,
    "reader.keepScreenOn" to SyncedPreferenceKey.Kind.BOOLEAN,
    "reader.fullscreen" to SyncedPreferenceKey.Kind.BOOLEAN,
    "reader.margin" to SyncedPreferenceKey.Kind.INT,
    "inTextComments" to SyncedPreferenceKey.Kind.BOOLEAN,
    "inTextReactions" to SyncedPreferenceKey.Kind.BOOLEAN,
    "inTextQuotes" to SyncedPreferenceKey.Kind.BOOLEAN,
    "defaultCategory" to SyncedPreferenceKey.Kind.STRING,
    "askCategory" to SyncedPreferenceKey.Kind.BOOLEAN,
    "defaultChapterFilterRead" to SyncedPreferenceKey.Kind.LONG,
    "defaultChapterFilterDownloaded" to SyncedPreferenceKey.Kind.LONG,
    "defaultChapterFilterBookmarked" to SyncedPreferenceKey.Kind.LONG,
    "defaultChapterSort" to SyncedPreferenceKey.Kind.LONG,
    "defaultChapterDisplay" to SyncedPreferenceKey.Kind.LONG,
    "defaultChapterSortDirection" to SyncedPreferenceKey.Kind.LONG,
)

class SyncedPreferenceKeyTest {

    @Test
    fun theAllowListHoldsOnlyTheKeysOfD10WithTheirTypes() {
        assertEquals(D10_KEYS, SyncedPreferenceKey.entries.associate { it.key to it.kind })
        assertEquals(D10_KEYS.keys, SyncedPreferenceKey.keys)
    }

    @Test
    fun eachKeyNamesOnePreferenceOfTheClassesAndNoOtherOneIsSynced() {
        val store = InMemoryPreferenceStore()
        val holders = listOf(UiPreferences(store), ReaderPreferences(store), LibraryPreferences(store),
            SourcePreferences(store), DownloadPreferences(store), BasePreferences(store),
            NetworkPreferences(store, isDebugBuild = false))
        val synced = holders.flatMap(::preferencesOf).map { it.key() }.filter { it in SyncedPreferenceKey.keys }

        assertEquals(D10_KEYS.keys.sorted(), synced.sorted())
    }

    @Test
    fun aKeyOffTheListIsNoSyncedOne() {
        assertNull(SyncedPreferenceKey.of("source_languages"))
        assertEquals(SyncedPreferenceKey.ASK_CATEGORY, SyncedPreferenceKey.of("askCategory"))
    }
}

// The preferences a holder exposes, read through its getters as the screens read them.
private fun preferencesOf(holder: Any): List<Preference<*>> = holder.javaClass.methods
    .filter { it.parameterCount == 0 && Preference::class.java.isAssignableFrom(it.returnType) }
    .map { it.invoke(holder) as Preference<*> }
