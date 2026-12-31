// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, the data group of app/src/main/java/eu/kanade/presentation/more/settings/
// screen/SettingsDataScreen.kt.
// Modified for Novel Realm: a screen of its own, the backup living elsewhere; the deletion of every download, asked
// first since it cannot be undone, beside the chapter cache.
package com.novelrealm.mobile.feature.settings.storage

import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmDialog
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmEvents
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmation
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.notice.NrToast
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.ui.lifecycle.ReloadEffect
import com.novelrealm.mobile.core.ui.settings.PreferenceScaffold
import com.novelrealm.mobile.feature.settings.sync.syncScreen

@Composable
fun StorageSettingsScreen(navigation: StorageSettingsNavigation, modifier: Modifier = Modifier,
    viewModel: StorageSettingsViewModel = viewModel(factory = StorageSettingsViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val format = { bytes: Long -> Formatter.formatFileSize(context, bytes) }
    var confirm by rememberSaveable { mutableStateOf(false) }

    NrToast(state.notices) { viewModel.onAction(StorageSettingsAction.NoticeShown(it)) }
    ReloadEffect { viewModel.onAction(StorageSettingsAction.Refresh) }

    PreferenceScaffold(NrTopBarSpec(stringResource(R.string.settings_storage_title), navigation.onBack),
        syncScreen(navigation.onNovel) + storagePreferences(state, format, { confirm = true }, viewModel::onAction),
        modifier)

    if (confirm) {
        NrConfirmDialog(NrConfirmation(stringResource(R.string.settings_delete_downloads_confirm),
            stringResource(R.string.settings_delete_all_downloads_warning), stringResource(R.string.common_delete),
            destructive = true),
            NrConfirmEvents({
                confirm = false
                viewModel.onAction(StorageSettingsAction.DeleteAllDownloads)
            }, { confirm = false }))
    }
}

/** The rows of the storage settings, for the search of the settings to read. */
@Composable
fun storageSearchScreen(
    viewModel: StorageSettingsViewModel = viewModel(factory = StorageSettingsViewModel.Factory),
): List<Preference> {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    return syncScreen(null) + storagePreferences(state, { Formatter.formatFileSize(context, it) }, {}) {}
}

/** Mihon's data group: the gauge, the downloads, the chapter cache and its clearing at launch. */
@Composable
private fun storagePreferences(state: StorageSettingsUiState, format: (Long) -> String, onDeleteAll: () -> Unit,
    onAction: (StorageSettingsAction) -> Unit): List<Preference> {
    val usage = state.usage
    val used = usage?.downloads?.used ?: 0L
    val cache = usage?.chapterCacheBytes ?: 0L

    return listOf(
        Preference.Group(stringResource(R.string.settings_storage_usage_title), listOf(
            Preference.Custom(stringResource(R.string.settings_storage_internal_label),
                stringResource(R.string.settings_storage_available_label)) { StorageInfo(usage, format) },
            Preference.Text(stringResource(R.string.settings_delete_downloads_label),
                PreferenceOptions(stringResource(R.string.settings_storage_used_message, format(used)),
                    enabled = used > 0L), onClick = onDeleteAll),
            Preference.Text(stringResource(R.string.settings_chapter_cache_label),
                PreferenceOptions(stringResource(R.string.settings_chapter_cache_used_message, format(cache))),
                onClick = { onAction(StorageSettingsAction.ClearChapterCache) }),
            Preference.Switch(stringResource(R.string.settings_chapter_cache_auto_clear_label),
                state.autoClearChapterCache, { onAction(StorageSettingsAction.SetAutoClearChapterCache(it)) }),
        )),
    )
}
