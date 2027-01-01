// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/domain/source/service/SourcePreferences.kt.
// Modified for Novel Realm: these preferences keep the sites added from the index and their last names and languages.
// RepositoryStore and ExtensionManager keep the repositories and their installed extensions on the phone.
package com.novelrealm.mobile.core.preference.settings

import com.novelrealm.mobile.core.data.migration.settings.MigrationFlag
import com.novelrealm.mobile.core.data.migration.settings.MigrationSortDirection
import com.novelrealm.mobile.core.data.migration.settings.MigrationSortMode
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.sources.SourceLanguages
import com.novelrealm.mobile.core.preference.library.LibraryDisplayMode
import com.novelrealm.mobile.core.preference.store.Preference
import com.novelrealm.mobile.core.preference.store.PreferenceStore
import com.novelrealm.mobile.core.preference.store.getEnum
import com.novelrealm.mobile.core.preference.store.getEnumSet
import com.novelrealm.mobile.core.preference.store.getLongArray
import java.util.Locale

private const val STUB_SEPARATOR = '\u001F'

/** The name and language of an extension the member added, kept for when it leaves the index. */
data class ExtensionStub(val key: String, val name: String, val language: String)

/** What the member chose about the sources: Explorer's languages, extensions, pins and hidden sources, migrations. */
class SourcePreferences(
    private val preferenceStore: PreferenceStore,
    deviceLanguage: String = Locale.getDefault().language,
) {

    val sourceDisplayMode: Preference<LibraryDisplayMode> = preferenceStore.getObjectFromString(
        "pref_display_mode_catalogue",
        LibraryDisplayMode.default,
        LibraryDisplayMode.Serializer::serialize,
        LibraryDisplayMode.Serializer::deserialize,
    )

    /** As Mihon's default: the sites of several languages, English, and the language of the device. */
    val enabledLanguages: Preference<Set<String>> =
        preferenceStore.getStringSet("source_languages", setOf(SourceLanguages.MULTI, "en", deviceLanguage))

    /** What the sites show, by rating, that Explorer leaves out. */
    val hiddenRatings: Preference<Set<ContentRating>> = preferenceStore.getEnumSet(HIDDEN_RATINGS_KEY, emptySet())

    /** Whether [hiddenRatings] leave out the extensions already installed as well, as Mihon does by default. */
    val applyRatingsToInstalled: Preference<Boolean> =
        preferenceStore.getBoolean("apply_content_warnings_to_installed", true)

    val hideInLibraryItems: Preference<Boolean> = preferenceStore.getBoolean("browse_hide_in_library_items", false)

    /** The keys of the site files the member added, Mihon's installed extensions. */
    val addedExtensions: Preference<Set<String>> = preferenceStore.getStringSet("added_extensions", emptySet())

    /** Source ids, as strings, as Mihon keeps them. */
    val disabledSources: Preference<Set<String>> = preferenceStore.getStringSet("hidden_catalogues", emptySet())

    val pinnedSources: Preference<Set<String>> = preferenceStore.getStringSet("pinned_catalogues", emptySet())

    val lastUsedSource: Preference<Long> = preferenceStore.getLong(Preference.appStateKey("last_catalogue_source"), -1)

    /** Whether a global search, and the search of a migration, shows only the sources that found something. */
    val globalSearchFilterState: Preference<Boolean> =
        preferenceStore.getBoolean(Preference.appStateKey("has_filters_toggle_state"), false)

    val migrationSortingMode: Preference<MigrationSortMode> =
        preferenceStore.getEnum("pref_migration_sorting", MigrationSortMode.Alphabetical)

    val migrationSortingDirection: Preference<MigrationSortDirection> =
        preferenceStore.getEnum("pref_migration_direction", MigrationSortDirection.Ascending)

    /** The ids of the target sources, the first searched first; empty until the member chose them. */
    val migrationSources: Preference<List<Long>> = preferenceStore.getLongArray("migration_sources", emptyList())

    val migrationFlags: Preference<Set<MigrationFlag>> = preferenceStore.getObjectFromInt(
        key = "migration_flags",
        defaultValue = MigrationFlag.entries.toSet(),
        serializer = MigrationFlag::toBit,
        deserializer = MigrationFlag::fromBit,
    )

    val migrationDeepSearchMode: Preference<Boolean> = preferenceStore.getBoolean("migration_deep_search", false)

    val migrationPrioritizeByChapters: Preference<Boolean> =
        preferenceStore.getBoolean("migration_prioritize_by_chapters", false)

    val migrationHideUnmatched: Preference<Boolean> = preferenceStore.getBoolean("migration_hide_unmatched", false)

    val migrationHideWithoutUpdates: Preference<Boolean> =
        preferenceStore.getBoolean("migration_hide_without_updates", false)

    /** What [rememberExtension] kept of the extension [key], null when it never saw it. */
    fun extensionStub(key: String): ExtensionStub? = stub(key).get()
        .takeIf { STUB_SEPARATOR in it }
        ?.let { ExtensionStub(key, it.substringAfter(STUB_SEPARATOR), it.substringBefore(STUB_SEPARATOR)) }

    /**
     * Keeps the name and language of the extension [key], as Mihon's `insertStubSource` does for every source it
     * loads, so that it can still be named once its site file leaves the index; written only when they change.
     */
    fun rememberExtension(key: String, name: String, language: String) {
        val stub = stub(key)
        val value = "$language$STUB_SEPARATOR$name"

        if (stub.get() != value) stub.set(value)
    }

    private fun stub(key: String): Preference<String> =
        preferenceStore.getString(STUB_KEY + key, "")

    internal companion object {
        /** The start of the keys of the extensions remembered, whose key ends each. */
        val STUB_KEY = Preference.appStateKey("extension_stub_")

        val HIDDEN_RATINGS_KEY = Preference.privateKey("hidden_content_ratings")
    }
}
