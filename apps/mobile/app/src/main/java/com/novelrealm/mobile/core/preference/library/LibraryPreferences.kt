// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, domain/src/main/java/tachiyomi/domain/library/service/LibraryPreferences.kt.
// Modified for Novel Realm: manga renamed novel; no tracker filter, local badge, file-name or chapter-hash setting;
// the shelf a novel joins is the uuid of its category beside an « always ask » switch, as the sync keeps a category by
// its uuid, never by its id on one phone; the chapter defaults of a new novel are set by the chapter-flag interactors;
// ChapterSwipeAction named ChapterSwipe and TriState TriStateFilter, as the names of actions and states are kept for
// the screens.
package com.novelrealm.mobile.core.preference.library

import com.novelrealm.mobile.core.preference.checkbox.TriStateFilter
import com.novelrealm.mobile.core.preference.store.Preference
import com.novelrealm.mobile.core.preference.store.PreferenceStore
import com.novelrealm.mobile.core.preference.store.getEnum
import com.novelrealm.mobile.core.preference.synced.SyncedPreferenceKey

// Mihon's chapter flags for « all chapters », « source order », « name » and « descending »: all zero bits.
private const val CHAPTER_FLAGS_DEFAULT = 0L

/** How the library is shown, filtered, sorted and updated, and the defaults of a novel's chapter list. */
class LibraryPreferences(private val preferenceStore: PreferenceStore) {

    val displayMode: Preference<LibraryDisplayMode> = preferenceStore.getObjectFromString(
        "pref_display_mode_library",
        LibraryDisplayMode.default,
        LibraryDisplayMode.Serializer::serialize,
        LibraryDisplayMode.Serializer::deserialize,
    )

    val sortingMode: Preference<LibrarySort> = preferenceStore.getObjectFromString(
        "library_sorting_mode",
        LibrarySort.default,
        LibrarySort.Serializer::serialize,
        LibrarySort.Serializer::deserialize,
    )

    val randomSortSeed: Preference<Int> = preferenceStore.getInt("library_random_sort_seed", 0)

    val portraitColumns: Preference<Int> =
        preferenceStore.getInt("pref_library_columns_portrait_key", DEFAULT_PORTRAIT_COLUMNS)

    val landscapeColumns: Preference<Int> = preferenceStore.getInt("pref_library_columns_landscape_key", 0)

    val lastUpdatedTimestamp: Preference<Long> =
        preferenceStore.getLong(Preference.appStateKey("library_update_last_timestamp"), 0L)

    val hideLibraryNotificationTitles: Preference<Boolean> =
        preferenceStore.getBoolean("hide_library_notification_titles", false)

    val autoUpdateInterval: Preference<Int> = preferenceStore.getInt("pref_library_update_interval_key", 0)

    val autoUpdateDeviceRestrictions: Preference<Set<String>> =
        preferenceStore.getStringSet("library_update_restriction", setOf(DEVICE_ONLY_ON_WIFI))

    val autoUpdateNovelRestrictions: Preference<Set<String>> = preferenceStore.getStringSet(
        "library_update_manga_restriction",
        setOf(NOVEL_HAS_UNREAD, NOVEL_NON_COMPLETED, NOVEL_NON_READ, NOVEL_OUTSIDE_RELEASE_PERIOD),
    )

    val autoUpdateMetadata: Preference<Boolean> = preferenceStore.getBoolean("auto_update_metadata", false)

    val showContinueReadingButton: Preference<Boolean> =
        preferenceStore.getBoolean("display_continue_reading_button", false)

    val markDuplicateReadChapterAsRead: Preference<Set<String>> =
        preferenceStore.getStringSet("mark_duplicate_read_chapter_read", emptySet())

    val filterDownloaded: Preference<TriStateFilter> =
        preferenceStore.getEnum("pref_filter_library_downloaded_v2", TriStateFilter.DISABLED)

    val filterUnread: Preference<TriStateFilter> =
        preferenceStore.getEnum("pref_filter_library_unread_v2", TriStateFilter.DISABLED)

    val filterStarted: Preference<TriStateFilter> =
        preferenceStore.getEnum("pref_filter_library_started_v2", TriStateFilter.DISABLED)

    val filterBookmarked: Preference<TriStateFilter> =
        preferenceStore.getEnum("pref_filter_library_bookmarked_v2", TriStateFilter.DISABLED)

    val filterCompleted: Preference<TriStateFilter> =
        preferenceStore.getEnum("pref_filter_library_completed_v2", TriStateFilter.DISABLED)

    val filterIntervalCustom: Preference<TriStateFilter> =
        preferenceStore.getEnum("pref_filter_library_interval_custom", TriStateFilter.DISABLED)

    val downloadBadge: Preference<Boolean> = preferenceStore.getBoolean("display_download_badge", false)

    val unreadBadge: Preference<Boolean> = preferenceStore.getBoolean("display_unread_badge", true)

    val languageBadge: Preference<Boolean> = preferenceStore.getBoolean("display_language_badge", false)

    val newShowUpdatesCount: Preference<Boolean> = preferenceStore.getBoolean("library_show_updates_count", true)

    val newUpdatesCount: Preference<Int> =
        preferenceStore.getInt(Preference.appStateKey("library_unseen_updates_count"), 0)

    /** The uuid of the category a novel joins when it enters the library; empty for the default category. */
    val defaultCategory: Preference<String> = preferenceStore.getString(SyncedPreferenceKey.DEFAULT_CATEGORY.key, "")

    /** Whether adding a novel asks for its categories, Mihon's default category of -1. */
    val askCategory: Preference<Boolean> = preferenceStore.getBoolean(SyncedPreferenceKey.ASK_CATEGORY.key, true)

    val lastUsedCategory: Preference<Int> = preferenceStore.getInt(Preference.appStateKey("last_used_category"), 0)

    val categoryTabs: Preference<Boolean> = preferenceStore.getBoolean("display_category_tabs", true)

    val categoryNumberOfItems: Preference<Boolean> = preferenceStore.getBoolean("display_number_of_items", false)

    val categorizedDisplaySettings: Preference<Boolean> = preferenceStore.getBoolean("categorized_display", false)

    val updateCategories: Preference<Set<String>> =
        preferenceStore.getStringSet(LIBRARY_UPDATE_CATEGORIES_PREF_KEY, emptySet())

    val updateCategoriesExclude: Preference<Set<String>> =
        preferenceStore.getStringSet(LIBRARY_UPDATE_CATEGORIES_EXCLUDE_PREF_KEY, emptySet())

    val filterChapterByRead: Preference<Long> = chapterDefault(SyncedPreferenceKey.DEFAULT_CHAPTER_FILTER_READ)

    val filterChapterByDownloaded: Preference<Long> =
        chapterDefault(SyncedPreferenceKey.DEFAULT_CHAPTER_FILTER_DOWNLOADED)

    val filterChapterByBookmarked: Preference<Long> =
        chapterDefault(SyncedPreferenceKey.DEFAULT_CHAPTER_FILTER_BOOKMARKED)

    /** By source order, number or upload date. */
    val sortChapterBySourceOrNumber: Preference<Long> = chapterDefault(SyncedPreferenceKey.DEFAULT_CHAPTER_SORT)

    val displayChapterByNameOrNumber: Preference<Long> = chapterDefault(SyncedPreferenceKey.DEFAULT_CHAPTER_DISPLAY)

    val sortChapterByAscendingOrDescending: Preference<Long> =
        chapterDefault(SyncedPreferenceKey.DEFAULT_CHAPTER_SORT_DIRECTION)

    val autoClearChapterCache: Preference<Boolean> = preferenceStore.getBoolean("auto_clear_chapter_cache", false)

    val hideMissingChapters: Preference<Boolean> =
        preferenceStore.getBoolean("pref_hide_missing_chapter_indicators", false)

    val swipeToStartAction: Preference<ChapterSwipe> =
        preferenceStore.getEnum("pref_chapter_swipe_end_action", ChapterSwipe.ToggleBookmark)

    val swipeToEndAction: Preference<ChapterSwipe> =
        preferenceStore.getEnum("pref_chapter_swipe_start_action", ChapterSwipe.ToggleRead)

    val updateNovelTitles: Preference<Boolean> = preferenceStore.getBoolean("pref_update_library_manga_titles", false)

    private fun chapterDefault(key: SyncedPreferenceKey): Preference<Long> =
        preferenceStore.getLong(key.key, CHAPTER_FLAGS_DEFAULT)

    enum class ChapterSwipe {
        ToggleRead,
        ToggleBookmark,
        Download,
        Disabled,
    }

    companion object {
        const val DEFAULT_PORTRAIT_COLUMNS = 2

        const val DEVICE_ONLY_ON_WIFI = "wifi"
        const val DEVICE_NETWORK_NOT_METERED = "network_not_metered"
        const val DEVICE_CHARGING = "ac"

        const val NOVEL_NON_COMPLETED = "manga_ongoing"
        const val NOVEL_HAS_UNREAD = "manga_fully_read"
        const val NOVEL_NON_READ = "manga_started"
        const val NOVEL_OUTSIDE_RELEASE_PERIOD = "manga_outside_release_period"

        const val MARK_DUPLICATE_CHAPTER_READ_NEW = "new"
        const val MARK_DUPLICATE_CHAPTER_READ_EXISTING = "existing"

        private const val LIBRARY_UPDATE_CATEGORIES_PREF_KEY = "library_update_categories"
        private const val LIBRARY_UPDATE_CATEGORIES_EXCLUDE_PREF_KEY = "library_update_categories_exclude"
    }
}
