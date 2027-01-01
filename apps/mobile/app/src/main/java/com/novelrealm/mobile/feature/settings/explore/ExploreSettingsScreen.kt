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
// SettingsBrowseScreen.kt.
// Modified for Novel Realm: the window of the content is that of the kit, and no row asks for the lock of the phone.
package com.novelrealm.mobile.feature.settings.explore

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.ui.settings.PreferenceScaffold

@Composable
fun ExploreSettingsScreen(navigation: ExploreSettingsNavigation, modifier: Modifier = Modifier,
    viewModel: ExploreSettingsViewModel = viewModel(factory = ExploreSettingsViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    PreferenceScaffold(NrTopBarSpec(stringResource(R.string.common_explore_title), navigation.onBack),
        explorePreferences(state, navigation.onRepositories, viewModel::onAction), modifier)
}

/** The rows of the settings of Explorer, for the search of the settings to read. */
@Composable
fun exploreSearchScreen(
    viewModel: ExploreSettingsViewModel = viewModel(factory = ExploreSettingsViewModel.Factory),
): List<Preference> {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    return explorePreferences(state, {}) {}
}

@Composable
private fun explorePreferences(state: ExploreSettingsUiState, onRepositories: () -> Unit,
    onAction: (ExploreSettingsAction) -> Unit): List<Preference> = listOf(
    Preference.Group(stringResource(R.string.explore_sources_tab_label), listOf(
        Preference.Switch(stringResource(R.string.settings_explore_hide_library_label), state.hideInLibrary,
            { onAction(ExploreSettingsAction.HideInLibrary(it)) }),
        Preference.Text(stringResource(R.string.explore_repositories_title), PreferenceOptions(
            pluralStringResource(R.plurals.explore_repositories_count, state.repositories, state.repositories)),
            onClick = onRepositories),
    )),
    Preference.Group(stringResource(R.string.explore_extensions_tab_label), listOf(
        allowedContent(state.allowedRatings, onAction),
        Preference.Switch(stringResource(R.string.settings_explore_installed_label), state.applyToInstalled,
            { onAction(ExploreSettingsAction.ApplyToInstalled(it)) },
            PreferenceOptions(stringResource(R.string.settings_explore_installed_summary))),
        Preference.Info(stringResource(R.string.settings_explore_content_info)),
    )),
)

@Composable
private fun allowedContent(allowed: Set<ContentRating>, onAction: (ExploreSettingsAction) -> Unit) =
    Preference.MultiChoice(stringResource(R.string.settings_explore_content_label),
        allowed.map { it.name }.toSet(), ContentRating.entries.associate { it.name to stringResource(it.label) },
        { picked -> onAction(ExploreSettingsAction.AllowRatings(picked.map(ContentRating::valueOf).toSet())) },
        stringResource(R.string.common_none))

@get:StringRes
private val ContentRating.label: Int
    get() = when (this) {
        ContentRating.SAFE -> R.string.settings_explore_safe_label
        ContentRating.MIXED -> R.string.settings_explore_mixed_label
        ContentRating.ADULT -> R.string.explore_extension_adult_label
    }
