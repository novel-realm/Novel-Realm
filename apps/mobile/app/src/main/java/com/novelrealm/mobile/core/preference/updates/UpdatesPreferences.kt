// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, domain/src/main/java/tachiyomi/domain/updates/service/UpdatesPreferences.kt.
// Modified for Novel Realm: no excluded-scanlator filter; TriState named TriStateFilter; the
// categories are named by the key the other settings name them by, never by their id on this phone.
package com.novelrealm.mobile.core.preference.updates

import com.novelrealm.mobile.core.preference.checkbox.TriStateFilter
import com.novelrealm.mobile.core.preference.store.Preference
import com.novelrealm.mobile.core.preference.store.PreferenceStore
import com.novelrealm.mobile.core.preference.store.getEnum

/** The filters of the Updates tab, kept in the settings of the account. */
class UpdatesPreferences(preferenceStore: PreferenceStore) {

    val filterDownloaded: Preference<TriStateFilter> =
        preferenceStore.getEnum("pref_filter_updates_downloaded", TriStateFilter.DISABLED)

    val filterUnread: Preference<TriStateFilter> =
        preferenceStore.getEnum("pref_filter_updates_unread", TriStateFilter.DISABLED)

    val filterStarted: Preference<TriStateFilter> =
        preferenceStore.getEnum("pref_filter_updates_started", TriStateFilter.DISABLED)

    val filterBookmarked: Preference<TriStateFilter> =
        preferenceStore.getEnum("pref_filter_updates_bookmarked", TriStateFilter.DISABLED)

    val filterIncludedCategories: Preference<Set<String>> =
        preferenceStore.categoryKeys("pref_filter_updates_included_categories")

    val filterExcludedCategories: Preference<Set<String>> =
        preferenceStore.categoryKeys("pref_filter_updates_excluded_categories")
}

private const val KEY_SEPARATOR = ","

private fun PreferenceStore.categoryKeys(key: String): Preference<Set<String>> = getObjectFromString(key, emptySet(),
    serializer = { it.joinToString(KEY_SEPARATOR) },
    deserializer = { it.split(KEY_SEPARATOR).filterTo(LinkedHashSet(), String::isNotEmpty) })
