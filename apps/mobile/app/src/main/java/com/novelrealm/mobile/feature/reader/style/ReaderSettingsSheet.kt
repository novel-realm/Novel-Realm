// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.reader.style

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.choice.NrChoice
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceGroup
import com.novelrealm.mobile.core.designsystem.choice.NrSegments
import com.novelrealm.mobile.core.designsystem.frame.FrameBanner
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.designsystem.preferencescreen.PreferenceScreen
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.sheet.AdaptiveSheet
import com.novelrealm.mobile.core.designsystem.sheetmotion.rememberSheetExit
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.preference.reader.ReaderFont
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.preference.reader.ReaderTheme
import com.novelrealm.mobile.core.ui.readertext.readerTextStyle
import com.novelrealm.mobile.feature.reader.settings.ReaderSettingsAction
import com.novelrealm.mobile.feature.reader.settings.ReaderSettingsUiState
import com.novelrealm.mobile.feature.reader.settings.ReaderSettingsViewModel
import com.novelrealm.mobile.feature.reader.settings.readerPreferences
import com.novelrealm.mobile.feature.reader.settings.spoilerFeedback

private const val LARGE_TYPE = 1.35f
private const val MAX_SHEET_FRACTION = 0.78f

@Composable
internal fun NrAppearance.ReaderSettingsPanel(onDismiss: () -> Unit,
    model: ReaderSettingsViewModel = viewModel(factory = ReaderSettingsViewModel.Factory)) {
    val state by model.uiState.collectAsStateWithLifecycle()

    this.ReaderSettingsSheet(state, model::onAction, onDismiss)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NrAppearance.ReaderSettingsSheet(state: ReaderSettingsUiState,
    onAction: (ReaderSettingsAction) -> Unit, onDismiss: () -> Unit) {
    val appearance = this
    val title = stringResource(R.string.reader_style_title)
    val exit = rememberSheetExit(onDismiss)

    BoxWithConstraints {
        val limit = maxHeight * MAX_SHEET_FRACTION
        appearance.AdaptiveSheet(exit) {
            Column(Modifier.fillMaxWidth().heightIn(max = limit).semantics { paneTitle = title }) {
                AppBar(title, options = AppBarOptions(windowInsets = WindowInsets(0), actions = {
                    NrIconButton(NrIconButtonSpec(stringResource(R.string.common_close), Icons.Outlined.Close),
                        { exit.leave() }, owner = appearance)
                }))

                FrameBanner(spoilerFeedback(state) { onAction(ReaderSettingsAction.RetrySpoilers) })
                PreferenceScreen(readerPreferences(state, appearance, onAction), Modifier.weight(1f, fill = false))
            }
        }
    }
}

@Composable
internal fun displayChoices(prefs: ReaderSettings, update: ReaderSettingsUpdate, appearance: NrAppearance):
    List<Preference.Custom> = listOf(
    displayChoice(stringResource(R.string.reader_settings_background_label),
        stringResource(prefs.theme.labelResource())) {
        PaperChoices(prefs.theme) { theme -> update { it.copy(theme = theme) } }
    },
    displayChoice(stringResource(R.string.reader_settings_font_label), stringResource(prefs.font.labelResource())) {
        val fonts = ReaderFont.entries.map {
            val type = readerTextStyle(MaterialTheme.typography.labelLarge, prefs.copy(font = it).type)
            NrChoice(it, stringResource(it.labelResource()), fontFamily = type.fontFamily)
        }

        NrSegments(NrChoiceGroup(fonts, prefs.font), { font -> update { it.copy(font = font) } }, owner = appearance)
    },
)

private fun displayChoice(title: String, value: String, content: @Composable () -> Unit) =
    Preference.Custom(title, value) {
        Column(Modifier.padding(NrSpace.lg), verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
            NrText(NrTextRole.Body, title)
            content()
        }
    }

@Composable
private fun PaperChoices(selected: ReaderTheme, onSelect: (ReaderTheme) -> Unit) {
    val columns = if (LocalDensity.current.fontScale >= LARGE_TYPE) 2 else ReaderTheme.entries.size
    val haptics = rememberNrHaptics()
    Column(Modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        ReaderTheme.entries.chunked(columns).forEach { themes ->
            Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
                themes.forEach { theme ->
                    PaperChoice(theme, theme == selected, {
                        if (theme != selected) {
                            haptics.tick()
                            onSelect(theme)
                        }
                    }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PaperChoice(theme: ReaderTheme, selected: Boolean, onClick: () -> Unit,
    modifier: Modifier = Modifier) {
    val (paper, ink) = readerColors(theme)
    val colors = MaterialTheme.colorScheme
    val stroke = if (selected) NrLayout.focusStroke else NrLayout.hairline
    val outline = if (selected) colors.primary else colors.outline
    Column(modifier.clip(NrShape.small).selectable(selected, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().heightIn(min = NrSize.touch).background(paper, NrShape.small)
            .border(stroke, outline, NrShape.small), contentAlignment = Alignment.Center) {
            CompositionLocalProvider(LocalContentColor provides ink) {
                if (selected) NrIcon(NrIconSpec(Icons.Filled.Check))
                else NrText(NrTextRole.Label, "Aa", Modifier.clearAndSetSemantics {})
            }
        }

        NrText(NrTextRole.Meta, stringResource(theme.labelResource()))
    }
}
