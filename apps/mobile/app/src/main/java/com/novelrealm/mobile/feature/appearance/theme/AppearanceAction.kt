package com.novelrealm.mobile.feature.appearance.theme

import com.novelrealm.mobile.core.data.preferences.AppTheme
import com.novelrealm.mobile.core.data.preferences.ThemeMode
import com.novelrealm.mobile.core.ui.date.CalendarDateFormat

sealed interface AppearanceAction {

    data class SelectThemeMode(val mode: ThemeMode) : AppearanceAction

    data class SelectAppTheme(val theme: AppTheme) : AppearanceAction

    data class SetPureBlack(val enabled: Boolean) : AppearanceAction

    data class SelectDateFormat(val format: CalendarDateFormat) : AppearanceAction

    data object Back : AppearanceAction
}
