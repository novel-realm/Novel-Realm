// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, domain/src/main/java/tachiyomi/domain/download/service/DownloadPreferences.kt.
// Modified for Novel Realm: a chapter is text, so no CBZ archive and no limit of pages downloaded at once.
package com.novelrealm.mobile.core.preference.settings

import com.novelrealm.mobile.core.preference.store.Preference
import com.novelrealm.mobile.core.preference.store.PreferenceStore

private const val PARALLEL_SOURCES = 5

/** When chapters download, and when they are deleted. */
class DownloadPreferences(preferenceStore: PreferenceStore) {

    val downloadOnlyOverWifi: Preference<Boolean> =
        preferenceStore.getBoolean("pref_download_only_over_wifi_key", true)

    val autoDownloadWhileReading: Preference<Int> = preferenceStore.getInt("auto_download_while_reading", 0)

    val removeAfterReadSlots: Preference<Int> = preferenceStore.getInt("remove_after_read_slots", -1)

    val removeAfterMarkedAsRead: Preference<Boolean> =
        preferenceStore.getBoolean("pref_remove_after_marked_as_read_key", false)

    val removeBookmarkedChapters: Preference<Boolean> = preferenceStore.getBoolean("pref_remove_bookmarked", false)

    val removeExcludeCategories: Preference<Set<String>> =
        preferenceStore.getStringSet(REMOVE_EXCLUDE_CATEGORIES_PREF_KEY, emptySet())

    val downloadNewChapters: Preference<Boolean> = preferenceStore.getBoolean("download_new", false)

    val downloadNewChapterCategories: Preference<Set<String>> =
        preferenceStore.getStringSet(DOWNLOAD_NEW_CATEGORIES_PREF_KEY, emptySet())

    val downloadNewChapterCategoriesExclude: Preference<Set<String>> =
        preferenceStore.getStringSet(DOWNLOAD_NEW_CATEGORIES_EXCLUDE_PREF_KEY, emptySet())

    val downloadNewUnreadChaptersOnly: Preference<Boolean> =
        preferenceStore.getBoolean("download_new_unread_chapters_only", false)

    val parallelSourceLimit: Preference<Int> =
        preferenceStore.getInt("download_parallel_source_limit", PARALLEL_SOURCES)

    companion object {
        private const val REMOVE_EXCLUDE_CATEGORIES_PREF_KEY = "remove_exclude_categories"
        private const val DOWNLOAD_NEW_CATEGORIES_PREF_KEY = "download_new_categories"
        private const val DOWNLOAD_NEW_CATEGORIES_EXCLUDE_PREF_KEY = "download_new_categories_exclude"
    }
}
