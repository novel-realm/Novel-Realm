package com.novelrealm.mobile.core.data.preferences

import androidx.annotation.StringRes
import com.novelrealm.mobile.R

// The ids are those of the web client (apps/web/src/features/profile/preferences.ts), which the account keeps: a
// setting changed on one side must be read by the other.

enum class ThemeMode(val id: String, @param:StringRes val label: Int) {
    SYSTEM("system", R.string.kit_theme_system_default_label),
    LIGHT("light", R.string.kit_theme_light_label),
    DARK("dark", R.string.kit_theme_dark_label);

    companion object {
        fun fromId(id: String?): ThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}
