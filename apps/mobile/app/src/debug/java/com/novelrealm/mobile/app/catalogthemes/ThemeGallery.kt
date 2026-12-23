package com.novelrealm.mobile.app.catalogthemes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.novelrealm.mobile.app.catalog.CatalogFamily
import com.novelrealm.mobile.app.root.AppSystemBars
import com.novelrealm.mobile.core.data.preferences.AppThemeChoice
import com.novelrealm.mobile.core.data.preferences.ThemeMode
import com.novelrealm.mobile.core.designsystem.colorscheme.system.PaletteOptions
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.ui.date.CalendarDateFormat
import com.novelrealm.mobile.feature.appearance.theme.AppearanceAction
import com.novelrealm.mobile.feature.appearance.theme.AppearanceContent
import com.novelrealm.mobile.feature.appearance.theme.AppearanceNavigation
import com.novelrealm.mobile.feature.appearance.theme.AppearanceUiState
import java.time.LocalDate

/** The day the date formats show on, fixed so that the screenshot of the page does not change with the date. */
private val CatalogDay = LocalDate.of(2026, 12, 7)

internal val ThemeGallery = CatalogFamily("Thèmes de l’application", "mihon-themes", page = { ThemeGalleryPage(this,
    it) })

@Composable
private fun ThemeGalleryPage(initial: NrAppearance, close: () -> Unit) {
    var mode by rememberSaveable { mutableStateOf(if (initial.dark) ThemeMode.DARK else ThemeMode.LIGHT) }
    var theme by rememberSaveable { mutableStateOf(com.novelrealm.mobile.core.data.preferences.AppTheme.named(
        initial.choice.theme.id) ?: com.novelrealm.mobile.core.data.preferences.AppTheme.DEFAULT) }
    var format by rememberSaveable { mutableStateOf(CalendarDateFormat.SYSTEM) }
    var black by rememberSaveable { mutableStateOf(initial.choice.pureBlack) }
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val choice = AppThemeChoice(theme, black)
    BackHandler(onBack = close)
    AppSystemBars(dark)
    NovelRealmTheme(NrAppearance(dark, initial.motion, PaletteOptions.fromId(choice.theme.id, choice.pureBlack))) {
        AppearanceContent(AppearanceUiState(mode, choice, format, CatalogDay), { action ->
            when (action) {
                is AppearanceAction.SelectThemeMode -> mode = action.mode
                is AppearanceAction.SelectAppTheme -> theme = action.theme
                is AppearanceAction.SetPureBlack -> black = action.enabled
                is AppearanceAction.SelectDateFormat -> format = action.format
                AppearanceAction.Back -> close()
            }
        }, AppearanceNavigation(close))
    }
}
