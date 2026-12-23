// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.data.preferences

import androidx.annotation.StringRes
import com.novelrealm.mobile.R

enum class AppTheme(val id: String, @param:StringRes val label: Int) {
    DEFAULT("novel-realm", R.string.kit_theme_default_label),
    MONET("monet", R.string.kit_theme_dynamic_label),
    BANNER("banner", R.string.kit_theme_from_banner_label),
    CATPPUCCIN("catppuccin", R.string.kit_theme_catppuccin_label),
    GREEN_APPLE("green-apple", R.string.kit_theme_green_apple_label),
    LAVENDER("lavender", R.string.kit_theme_lavender_label),
    MIDNIGHT_DUSK("midnight-dusk", R.string.kit_theme_midnight_dusk_label),
    NORD("nord", R.string.kit_theme_nord_label),
    STRAWBERRY_DAIQUIRI("strawberry-daiquiri", R.string.kit_theme_strawberry_daiquiri_label),
    TAKO("tako", R.string.kit_theme_tako_label),
    TEALTURQUOISE("teal-turquoise", R.string.kit_theme_teal_and_turquoise_label),
    TIDAL_WAVE("tidal-wave", R.string.kit_theme_tidal_wave_label),
    YINYANG("yin-yang", R.string.kit_theme_yin_yang_label),
    YOTSUBA("yotsuba", R.string.kit_theme_yotsuba_label),
    TOKYONIGHT("tokyo-night", R.string.kit_theme_tokyo_night_label),
    MONOCHROME("monochrome", R.string.kit_theme_monochrome_label);

    companion object {
        fun named(id: String?): AppTheme? = entries.firstOrNull { it.id == id }

        fun available(dynamic: Boolean) = entries.filter { it != MONET || dynamic }
    }
}

data class AppThemeChoice(val theme: AppTheme = AppTheme.DEFAULT, val pureBlack: Boolean = false)
