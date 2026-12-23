package com.novelrealm.mobile.feature.appearance.theme

import com.novelrealm.mobile.core.data.preferences.AppThemeChoice
import com.novelrealm.mobile.core.data.preferences.ThemeMode
import com.novelrealm.mobile.core.preference.settings.AppAppearance
import com.novelrealm.mobile.core.ui.date.CalendarDateFormat
import java.time.LocalDate

data class AppearanceUiState(
    val themeMode: ThemeMode,
    val choice: AppThemeChoice = AppThemeChoice(),
    val calendarFormat: CalendarDateFormat = CalendarDateFormat.SYSTEM,
    /** The day the date formats are shown on: today when null, a fixed day in the catalog of the debug build. */
    val exampleDay: LocalDate? = null,
)

internal fun AppAppearance.toAppearanceUiState(calendarFormat: CalendarDateFormat): AppearanceUiState =
    AppearanceUiState(themeMode = themeMode, choice = themeChoice, calendarFormat = calendarFormat)
