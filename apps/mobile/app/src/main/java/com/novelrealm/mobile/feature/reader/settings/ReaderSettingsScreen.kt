// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.reader.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.SpoilerMode
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.connectivity.networkAvailable
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrMessageActionSpec
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.designsystem.settingsitem.SliderSetting as PreferenceSliderSetting
import com.novelrealm.mobile.core.designsystem.spacing.padding
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.network.isConnectionFailure
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.settings.PreferenceScaffold
import com.novelrealm.mobile.feature.reader.style.ReaderPreview
import com.novelrealm.mobile.feature.reader.style.ReaderSettingsUpdate
import com.novelrealm.mobile.feature.reader.style.ReaderSlider
import com.novelrealm.mobile.feature.reader.style.SliderSetting
import com.novelrealm.mobile.feature.reader.style.discussionSwitches
import com.novelrealm.mobile.feature.reader.style.displayChoices
import kotlin.math.roundToInt

@Composable
fun ReaderSettingsScreen(navigation: ReaderSettingsNavigation, modifier: Modifier = Modifier,
    viewModel: ReaderSettingsViewModel = viewModel(factory = ReaderSettingsViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PreferenceScaffold(NrTopBarSpec(stringResource(R.string.reader_settings_title), navigation.onBack),
        listOf(Preference.Custom(stringResource(R.string.reader_settings_preview_label)) {
            ReaderPreview(state.preferences, Modifier.padding(vertical = MaterialTheme.padding.small))
        }) + readerPreferences(state, materialAppearance(), viewModel::onAction),
        modifier, spoilerFeedback(state) { viewModel.onAction(ReaderSettingsAction.RetrySpoilers) })
}

/**
 * Every other setting is the device's own, so a member who reads offline sees no failure before they choose: the row
 * itself then says why it cannot tell the setting.
 */
@Composable
internal fun spoilerFeedback(state: ReaderSettingsUiState, retry: () -> Unit): NrScreenFeedback {
    val quiet = state.spoilers == null && state.spoilerError?.isConnectionFailure == true && !networkAvailable()
    val error = state.spoilerError?.takeUnless { quiet } ?: return NrScreenFeedback.Ready

    return NrScreenFeedback(banner = NrMessage(error.toUiText().resolve(), "",
        NrMessageActionSpec(stringResource(R.string.common_retry), retry)))
}

@Composable
internal fun readerSearchScreen(
    viewModel: ReaderSettingsViewModel = viewModel(factory = ReaderSettingsViewModel.Factory),
): List<Preference> {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    return readerPreferences(state, materialAppearance()) {}
}

@Composable
internal fun readerPreferences(state: ReaderSettingsUiState, appearance: NrAppearance,
    onAction: (ReaderSettingsAction) -> Unit): List<Preference> {
    val prefs = state.preferences
    val locale = LocalConfiguration.current.locales[0]
    val update: ReaderSettingsUpdate = { onAction(ReaderSettingsAction.Update(it)) }
    val reset = state.resetId
    val size = SliderSetting(stringResource(R.string.reader_settings_text_size_label),
        stringResource(R.string.reader_settings_text_size_value, prefs.fontSize), ReaderSlider.FONT_SIZE)

    return listOf(
        Preference.Group(stringResource(R.string.reader_settings_display_heading),
            displayChoices(prefs, update, appearance) +
                (listOf(size) + readerLayoutSliders(prefs, locale)).map { slider(it, prefs, update) } +
                Preference.Switch(stringResource(R.string.reader_settings_justify_label), prefs.justify,
                    { value -> update { it.copy(justify = value) } })),
        Preference.Group(stringResource(R.string.reader_settings_screen_heading), listOf(
            Preference.Switch(stringResource(R.string.reader_settings_keep_screen_on_label), prefs.keepScreenOn,
                { value -> update { it.copy(keepScreenOn = value) } }),
            Preference.Switch(stringResource(R.string.reader_settings_fullscreen_label), prefs.fullscreen,
                { value -> update { it.copy(fullscreen = value) } }),
        )),
        Preference.Group(stringResource(R.string.reader_settings_navigation_heading), listOf(
            Preference.Switch(stringResource(R.string.reader_settings_volume_label), prefs.volumeKeys,
                { value -> update { it.copy(volumeKeys = value) } },
                PreferenceOptions(subtitle = stringResource(R.string.reader_settings_volume_summary))),
            Preference.Switch(stringResource(R.string.reader_settings_invert_volume_label), prefs.volumeKeysInverted,
                { value -> update { it.copy(volumeKeysInverted = value) } }, visible = prefs.volumeKeys),
        )),
        Preference.Group(stringResource(R.string.reader_settings_discussions_heading),
            discussionSwitches(prefs, update) + listOf(
                spoilerPreference(state, onAction),
                Preference.Info(stringResource(R.string.reader_settings_spoiler_info)),
            )),
        resetPreference(prefs, reset) {
            onAction(reset?.let { ReaderSettingsAction.ResolveReset(it, true) } ?: ReaderSettingsAction.Reset)
        },
    )
}

@Composable
private fun resetPreference(prefs: ReaderSettings, resetId: Long?, onClick: () -> Unit): Preference.Text {
    val label = if (resetId == null) R.string.reader_settings_reset_label
        else R.string.reader_settings_reset_cancel_label

    return Preference.Text(stringResource(label),
        PreferenceOptions(enabled = resetId != null || prefs != ReaderSettings.DEFAULT), onClick = onClick)
}

/** The row shows disabled until the account has told its setting. */
@Composable
private fun spoilerPreference(state: ReaderSettingsUiState, onAction: (ReaderSettingsAction) -> Unit): Preference.Item {
    val unknown = state.spoilers == null

    return Preference.Choice(stringResource(R.string.reader_settings_hide_spoilers_label), state.spoilers,
        spoilerModes(), { mode -> mode?.let { onAction(ReaderSettingsAction.Spoilers(it)) } },
        PreferenceOptions(enabled = !unknown && !state.savingSpoilers,
            subtitle = state.spoilerError?.takeIf { unknown }?.toUiText()?.resolve()))
}

@Composable
@ReadOnlyComposable
private fun spoilerModes(): Map<SpoilerMode?, String> = mapOf(
    SpoilerMode.READING to stringResource(R.string.reader_settings_progress_mode_reading_label),
    SpoilerMode.ALWAYS to stringResource(R.string.reader_settings_progress_mode_always_label),
    SpoilerMode.NEVER to stringResource(R.string.reader_settings_progress_mode_never_label),
)

/** A slider of the reader, on the positions of its steps, as the settings draw sliders. */
@Composable
private fun slider(setting: SliderSetting, prefs: ReaderSettings, update: ReaderSettingsUpdate):
    Preference.Slider {
    val slider = setting.slider
    val intervals = slider.steps + 1
    val stepSize = (slider.range.endInclusive - slider.range.start) / intervals
    val position = ((slider.read(prefs) - slider.range.start) / stepSize).roundToInt()

    return Preference.Slider(PreferenceSliderSetting(setting.label, 0..intervals, valueText = setting.valueLabel,
        pillColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        position, { index -> update { slider.write(it, slider.range.start + index * stepSize) } })
}
