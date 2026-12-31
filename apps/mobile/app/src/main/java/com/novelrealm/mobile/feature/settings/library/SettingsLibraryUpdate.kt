// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88,
// app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsLibraryScreen.kt
// (getGlobalUpdateGroup and getCategoriesLabel).
// Modified for Novel Realm: the rows of the kit; the categories' tri-state list by id, the default category as 0;
// the count of the new chapters shown on the Recents tab, which holds Updates.
package com.novelrealm.mobile.feature.settings.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preferencedialog.TriStateList
import com.novelrealm.mobile.core.designsystem.preferencedialog.TriStateListPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preferencedialog.TriStateSelection
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.preference.library.LibraryPreferences

/** Mihon's intervals of the automatic update, in hours, 0 for none. */
private val INTERVALS = listOf(0, 12, 24, 48, 72, 168)

private val INTERVAL_LABELS = INTERVALS.zip(listOf(
    R.string.settings_library_update_off_label,
    R.string.settings_library_update_12_hours_label,
    R.string.settings_library_update_daily_label,
    R.string.settings_library_update_2_days_label,
    R.string.settings_library_update_3_days_label,
    R.string.settings_library_update_weekly_label,
)).toMap()

private val DEVICE_LABELS = mapOf(
    LibraryPreferences.DEVICE_ONLY_ON_WIFI to R.string.settings_library_update_wifi_label,
    LibraryPreferences.DEVICE_NETWORK_NOT_METERED to R.string.settings_library_update_unmetered_label,
    LibraryPreferences.DEVICE_CHARGING to R.string.settings_library_update_charging_label,
)

private val NOVEL_LABELS = mapOf(
    LibraryPreferences.NOVEL_HAS_UNREAD to R.string.settings_library_update_skip_unread_label,
    LibraryPreferences.NOVEL_NON_READ to R.string.settings_library_update_skip_unstarted_label,
    LibraryPreferences.NOVEL_NON_COMPLETED to R.string.settings_library_update_skip_completed_label,
    LibraryPreferences.NOVEL_OUTSIDE_RELEASE_PERIOD to R.string.settings_library_update_predict_label,
)

/**
 * Mihon's « Global update »: how often the phone updates the library and on what network, which categories it reads,
 * whether it refreshes the details, the novels the smart update skips, and whether the Recents tab counts the new
 * chapters. It is off until the member chooses.
 */
@Composable
internal fun libraryUpdateGroup(state: SettingsLibraryUiState, onAction: (SettingsLibraryAction) -> Unit):
    Preference.Group {
    val update = state.update

    return Preference.Group(stringResource(R.string.settings_library_update_title), listOf(
        Preference.Choice(stringResource(R.string.settings_library_update_interval_label), update.intervalHours,
            INTERVAL_LABELS.mapValues { stringResource(it.value) },
            { onAction(SettingsLibraryAction.SetUpdateInterval(it)) }),
        Preference.MultiChoice(stringResource(R.string.settings_library_update_restrictions_label),
            update.deviceRestrictions, DEVICE_LABELS.mapValues { stringResource(it.value) },
            { onAction(SettingsLibraryAction.SetDeviceRestrictions(it)) }, stringResource(R.string.common_none),
            visible = update.intervalHours > 0),
        updateCategoriesPreference(state, onAction),
        Preference.Switch(stringResource(R.string.settings_library_update_metadata_label), update.refreshMetadata,
            { onAction(SettingsLibraryAction.SetRefreshMetadata(it)) },
            PreferenceOptions(subtitle = stringResource(R.string.settings_library_update_metadata_summary))),
        Preference.MultiChoice(stringResource(R.string.settings_library_update_smart_label),
            update.novelRestrictions, NOVEL_LABELS.mapValues { stringResource(it.value) },
            { onAction(SettingsLibraryAction.SetNovelRestrictions(it)) },
            stringResource(R.string.settings_library_update_smart_off_label)),
        Preference.Switch(stringResource(R.string.settings_library_update_tab_badge_label), update.showUpdatesCount,
            { onAction(SettingsLibraryAction.SetShowUpdatesCount(it)) }),
    ))
}

@Composable
private fun updateCategoriesPreference(state: SettingsLibraryUiState, onAction: (SettingsLibraryAction) -> Unit):
    Preference.Custom {
    val title = stringResource(R.string.settings_library_update_shelves_label)
    val defaultName = stringResource(R.string.library_default_shelf_label)
    val categories = mapOf(Category.UNCATEGORIZED_ID.toString() to defaultName) +
        state.categories.associate { it.settingKey to it.name }
    val update = state.update
    val summary = categoriesSummary(categories, update.includedCategories, update.excludedCategories,
        stringResource(R.string.settings_library_update_all_shelves_label) to
            stringResource(R.string.settings_library_update_no_shelf_label))
    val included = stringResource(R.string.settings_library_update_include_summary, summary.first)
    val excluded = stringResource(R.string.settings_library_update_exclude_summary, summary.second)
    val list = TriStateList(categories, TriStateSelection(update.includedCategories, update.excludedCategories),
        stringResource(R.string.settings_library_update_shelves_details))

    return Preference.Custom(title, "$included\n$excluded") {
        TriStateListPreferenceWidget(title, list, { chosen ->
            onAction(SettingsLibraryAction.SetUpdateCategories(chosen.included, chosen.excluded))
        }, PreferenceOptions(subtitle = "$included\n$excluded"))
    }
}

/**
 * Mihon's summary of the categories of the update, the included ones then the excluded ones: all, none, or their
 * names.
 */
internal fun categoriesSummary(categories: Map<String, String>, included: Set<String>, excluded: Set<String>,
    words: Pair<String, String>): Pair<String, String> {
    val (all, none) = words
    val includedNames = categories.filterKeys { it in included }.values
    val excludedNames = categories.filterKeys { it in excluded }.values
    val includedText = when {
        includedNames.isEmpty() -> if (excludedNames.size == categories.size) none else all
        includedNames.size == categories.size -> all
        else -> includedNames.joinToString()
    }

    val excludedText = when {
        excludedNames.isEmpty() -> none
        excludedNames.size == categories.size -> all
        else -> excludedNames.joinToString()
    }

    return includedText to excludedText
}
