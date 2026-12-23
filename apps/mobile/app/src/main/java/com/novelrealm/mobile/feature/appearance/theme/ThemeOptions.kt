// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.appearance.theme

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.preferences.AppTheme
import com.novelrealm.mobile.core.data.preferences.ThemeMode
import com.novelrealm.mobile.core.designsystem.choice.NrChoice
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceGroup
import com.novelrealm.mobile.core.designsystem.choice.NrSegments
import com.novelrealm.mobile.core.designsystem.colorscheme.system.PaletteOptions
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.themepicker.AppThemePicker

/** Mihon's « Thème » group: the mode, the palettes drawn as small apps, pure black in the dark, and the accent. */
@Composable
internal fun themePreferences(state: AppearanceUiState, change: (AppearanceAction) -> Unit,
    appearance: NrAppearance): Preference.Group = Preference.Group(
        stringResource(R.string.appearance_theme_title),
        listOf(
            Preference.Custom(stringResource(R.string.appearance_theme_mode_label),
                stringResource(R.string.appearance_theme_mode_summary)) { ThemeModeSelector(state.themeMode, change) },
            Preference.Custom(stringResource(R.string.appearance_app_theme_label),
                stringResource(R.string.appearance_app_theme_summary)) {
                ThemePalettePicker(state, change, appearance)
            },
            Preference.Switch(stringResource(R.string.appearance_pure_black_label), state.choice.pureBlack,
                { change(AppearanceAction.SetPureBlack(it)) },
                visible = state.themeMode != ThemeMode.LIGHT),
        ),
    )

@Composable
private fun ThemeModeSelector(mode: ThemeMode, change: (AppearanceAction) -> Unit) {
    val choices = ThemeMode.entries.map { NrChoice(it, stringResource(it.label)) }

    NrSegments(NrChoiceGroup(choices, mode), { change(AppearanceAction.SelectThemeMode(it)) },
        Modifier.padding(NrSpace.lg))
}

@Composable
private fun ThemePalettePicker(state: AppearanceUiState, change: (AppearanceAction) -> Unit,
    appearance: NrAppearance) {
    val choice = PaletteOptions.fromId(state.choice.theme.id, state.choice.pureBlack)

    AppThemePicker(choice.copy(seed = appearance.choice.seed), { palette ->
        AppTheme.named(palette.id)?.let { change(AppearanceAction.SelectAppTheme(it)) }
    }, appearance = appearance)
}
