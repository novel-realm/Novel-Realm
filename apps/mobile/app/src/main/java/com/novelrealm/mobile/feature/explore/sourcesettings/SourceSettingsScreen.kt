// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/browse/extension/details/
// SourcePreferencesScreen.kt.
// Modified for Novel Realm: the source lists its settings and the rows of our settings draw them, rather than the
// preference screen of Android a source fills; a password is typed hidden.
package com.novelrealm.mobile.feature.explore.sourcesettings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.source.setting.SourceSetting
import com.novelrealm.mobile.core.designsystem.frame.NrPhase
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.ui.settings.PreferenceScaffold

/** A setting whose key says it is a password, such as the one of a Komga server. */
private const val PASSWORD = "password"

@Composable
fun SourceSettingsScreen(navigation: SourceSettingsNavigation, modifier: Modifier = Modifier,
    viewModel: SourceSettingsViewModel = viewModel(factory = SourceSettingsViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val none = stringResource(R.string.common_none)

    PreferenceScaffold(NrTopBarSpec(state.name, navigation.onBack), state.settings.map { setting ->
        setting.preference(none) { viewModel.onAction(SourceSettingsAction.Change(it)) }
    }, modifier, NrScreenFeedback(phase = if (state.isLoading) NrPhase.Loading() else NrPhase.Content))
}

/** This setting as a row of our settings; [none] stands for a choice of several values without any. */
private fun SourceSetting.preference(none: String, onChange: (SourceSetting) -> Unit): Preference.Item = when (this) {
    is SourceSetting.Toggle -> Preference.Switch(title, on, { onChange(copy(on = it)) })
    is SourceSetting.Text -> Preference.EditText(title, value, { onChange(copy(value = it)) },
        secret = key.contains(PASSWORD, ignoreCase = true))
    is SourceSetting.Choice -> Preference.Choice(title, value, options.labels(), { onChange(copy(value = it)) })
    is SourceSetting.Choices ->
        Preference.MultiChoice(title, values, options.labels(), { onChange(copy(values = it)) }, none)
}

private fun List<SourceSetting.Option>.labels(): Map<String, String> = associate { it.value to it.label }
