// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/more/settings/screen/
// SettingsDownloadScreen.kt, with the downloaded-only switch and the queue entry of
// app/src/main/java/eu/kanade/presentation/more/MoreScreen.kt.
// Modified for Novel Realm: no download location, CBZ or page slots, a chapter being one text file in the app's own
// folder; the queue and the downloaded-only mode open the screen, the app having no More tab.
package com.novelrealm.mobile.feature.settings.downloads

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preferencedialog.TriStateList
import com.novelrealm.mobile.core.designsystem.preferencedialog.TriStateListPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preferencedialog.TriStateSelection
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.designsystem.settingsitem.SliderSetting
import com.novelrealm.mobile.core.ui.settings.PreferenceScaffold
import com.novelrealm.mobile.feature.settings.library.categoriesSummary

private const val MOST_PARALLEL_SOURCES = 10
private const val AHEAD_THREE = 3
private const val AHEAD_FIVE = 5
private const val AHEAD_TEN = 10

// Mihon's choices of the chapters downloaded ahead, none being off
private val DOWNLOAD_AHEAD = listOf(0, 2, AHEAD_THREE, AHEAD_FIVE, AHEAD_TEN)

// The chapter deleted after reading, from the one just read back: off is -1, Mihon's value for it
private val REMOVE_AFTER_READ_LABELS = listOf(
    R.string.settings_remove_after_read_disabled_label,
    R.string.settings_remove_after_read_last_label,
    R.string.settings_remove_after_read_second_label,
    R.string.settings_remove_after_read_third_label,
    R.string.settings_remove_after_read_fourth_label,
    R.string.settings_remove_after_read_fifth_label,
)

@Composable
fun DownloadSettingsScreen(navigation: DownloadSettingsNavigation, modifier: Modifier = Modifier,
    viewModel: DownloadSettingsViewModel = viewModel(factory = DownloadSettingsViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    PreferenceScaffold(NrTopBarSpec(stringResource(R.string.settings_downloads_title), navigation.onBack),
        downloadPreferences(state, navigation.onOpenQueue, viewModel::onAction), modifier)
}

/** The rows of the download settings, for the search of the settings to read. */
@Composable
fun downloadSearchScreen(
    viewModel: DownloadSettingsViewModel = viewModel(factory = DownloadSettingsViewModel.Factory),
): List<Preference> {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    return downloadPreferences(state, {}) {}
}

/** Mihon's order: the queue and the modes, the network, the removal, the automatic downloads, then reading ahead. */
@Composable
private fun downloadPreferences(state: DownloadSettingsUiState, onOpenQueue: () -> Unit,
    onAction: (DownloadSettingsAction) -> Unit): List<Preference> {
    val toggle = { setting: DownloadSwitch -> { on: Boolean -> onAction(DownloadSettingsAction.Toggle(setting, on)) } }

    return listOf(
        Preference.Text(stringResource(R.string.settings_download_queue_title),
            PreferenceOptions(queueSummary(state.queue)), onClick = onOpenQueue),
        Preference.Switch(stringResource(R.string.settings_downloaded_only_label),
            state.isOn(DownloadSwitch.DOWNLOADED_ONLY), toggle(DownloadSwitch.DOWNLOADED_ONLY),
            PreferenceOptions(stringResource(R.string.settings_filter_library_novels_label))),
        Preference.Switch(stringResource(R.string.settings_download_wifi_only_label),
            state.isOn(DownloadSwitch.WIFI_ONLY), toggle(DownloadSwitch.WIFI_ONLY)),
        Preference.Slider(SliderSetting(stringResource(R.string.settings_download_parallel_sources_label),
            1..MOST_PARALLEL_SOURCES, "${state.valueOf(DownloadNumber.PARALLEL_SOURCES)}"),
            state.valueOf(DownloadNumber.PARALLEL_SOURCES),
            { onAction(DownloadSettingsAction.Choose(DownloadNumber.PARALLEL_SOURCES, it)) }),
        removalGroup(state, onAction),
        autoDownloadGroup(state, onAction),
        downloadAheadGroup(state, onAction),
    )
}

@Composable
private fun removalGroup(state: DownloadSettingsUiState, onAction: (DownloadSettingsAction) -> Unit) =
    Preference.Group(stringResource(R.string.settings_chapter_removal_title), listOf(
        Preference.Switch(stringResource(R.string.settings_after_marked_read_label),
            state.isOn(DownloadSwitch.REMOVE_AFTER_MARKED_READ),
            { onAction(DownloadSettingsAction.Toggle(DownloadSwitch.REMOVE_AFTER_MARKED_READ, it)) }),
        Preference.Choice(stringResource(R.string.settings_remove_after_read_label),
            state.valueOf(DownloadNumber.REMOVE_AFTER_READ_SLOTS), removeSlots(),
            { onAction(DownloadSettingsAction.Choose(DownloadNumber.REMOVE_AFTER_READ_SLOTS, it)) }),
        Preference.Switch(stringResource(R.string.settings_remove_bookmarked_label),
            state.isOn(DownloadSwitch.REMOVE_BOOKMARKED),
            { onAction(DownloadSettingsAction.Toggle(DownloadSwitch.REMOVE_BOOKMARKED, it)) }),
        shelvesChoice(R.string.settings_remove_excluded_shelves_label, DownloadShelves.REMOVE_EXCLUDED, state,
            onAction),
    ))

@Composable
private fun autoDownloadGroup(state: DownloadSettingsUiState, onAction: (DownloadSettingsAction) -> Unit):
    Preference.Group {
    val on = state.isOn(DownloadSwitch.DOWNLOAD_NEW)

    return Preference.Group(stringResource(R.string.settings_auto_download_title), listOf(
        Preference.Switch(stringResource(R.string.settings_download_new_chapters_label), on,
            { onAction(DownloadSettingsAction.Toggle(DownloadSwitch.DOWNLOAD_NEW, it)) }),
        Preference.Switch(stringResource(R.string.settings_download_new_unread_only_label),
            state.isOn(DownloadSwitch.DOWNLOAD_NEW_UNREAD_ONLY),
            { onAction(DownloadSettingsAction.Toggle(DownloadSwitch.DOWNLOAD_NEW_UNREAD_ONLY, it)) }, visible = on),
        autoDownloadShelves(state, onAction).copy(visible = on),
    ))
}

/** Mihon's « Categories » row of the automatic downloads: one tri-state dialog that includes and excludes shelves. */
@Composable
private fun autoDownloadShelves(state: DownloadSettingsUiState, onAction: (DownloadSettingsAction) -> Unit):
    Preference.Custom {
    val title = stringResource(R.string.settings_library_update_shelves_label)
    val defaultName = stringResource(R.string.library_default_shelf_label)
    val shelves = state.shelfOptions.associate { it.key to (it.name ?: defaultName) }
    val chosen = TriStateSelection(state.keysOf(DownloadShelves.DOWNLOAD_NEW_INCLUDED),
        state.keysOf(DownloadShelves.DOWNLOAD_NEW_EXCLUDED))

    val (included, excluded) = categoriesSummary(shelves, chosen.included, chosen.excluded,
        stringResource(R.string.settings_library_update_all_shelves_label) to
            stringResource(R.string.settings_library_update_no_shelf_label))

    val summary = stringResource(R.string.settings_library_update_include_summary, included) + "\n" +
        stringResource(R.string.settings_library_update_exclude_summary, excluded)

    val list = TriStateList(shelves, chosen, stringResource(R.string.settings_download_new_shelves_details))

    return Preference.Custom(title, summary) {
        TriStateListPreferenceWidget(title, list, { picked ->
            onAction(DownloadSettingsAction.PickShelves(DownloadShelves.DOWNLOAD_NEW_INCLUDED, picked.included))
            onAction(DownloadSettingsAction.PickShelves(DownloadShelves.DOWNLOAD_NEW_EXCLUDED, picked.excluded))
        }, PreferenceOptions(subtitle = summary))
    }
}

@Composable
private fun downloadAheadGroup(state: DownloadSettingsUiState, onAction: (DownloadSettingsAction) -> Unit) =
    Preference.Group(stringResource(R.string.settings_download_ahead_title), listOf(
        Preference.Choice(stringResource(R.string.settings_download_ahead_label),
            state.valueOf(DownloadNumber.DOWNLOAD_AHEAD), aheadEntries(),
            { onAction(DownloadSettingsAction.Choose(DownloadNumber.DOWNLOAD_AHEAD, it)) }),
        Preference.Info(stringResource(R.string.settings_download_ahead_info)),
    ))

@Composable
private fun shelvesChoice(@StringRes title: Int, setting: DownloadShelves, state: DownloadSettingsUiState,
    onAction: (DownloadSettingsAction) -> Unit): Preference.MultiChoice {
    val defaultName = stringResource(R.string.library_default_shelf_label)
    val entries = state.shelfOptions.associate { it.key to (it.name ?: defaultName) }

    return Preference.MultiChoice(stringResource(title), state.keysOf(setting), entries,
        { onAction(DownloadSettingsAction.PickShelves(setting, it)) },
        stringResource(R.string.settings_library_update_no_shelf_label))
}

@Composable
@ReadOnlyComposable
private fun queueSummary(queue: QueueSummary): String {
    val remaining = pluralStringResource(R.plurals.settings_download_remaining, queue.queued, queue.queued)

    return if (queue.paused) stringResource(R.string.settings_download_paused_message, remaining) else remaining
}

@Composable
@ReadOnlyComposable
private fun removeSlots(): Map<Int, String> =
    REMOVE_AFTER_READ_LABELS.withIndex().associate { (index, label) -> index - 1 to stringResource(label) }

@Composable
@ReadOnlyComposable
private fun aheadEntries(): Map<Int, String> = DOWNLOAD_AHEAD.associateWith {
    if (it == 0) {
        stringResource(R.string.settings_download_ahead_disabled_label)
    } else {
        pluralStringResource(R.plurals.novel_download_next_chapters_count, it, it)
    }
}
