// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.colorscheme.system

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.novelrealm.mobile.core.designsystem.colorscheme.nature.GreenAppleColorScheme
import com.novelrealm.mobile.core.designsystem.colorscheme.nature.TealTurqoiseColorScheme
import com.novelrealm.mobile.core.designsystem.colorscheme.nature.TidalWaveColorScheme
import com.novelrealm.mobile.core.designsystem.colorscheme.nature.YotsubaColorScheme
import com.novelrealm.mobile.core.designsystem.colorscheme.neutral.MonochromeColorScheme
import com.novelrealm.mobile.core.designsystem.colorscheme.neutral.YinYangColorScheme
import com.novelrealm.mobile.core.designsystem.colorscheme.night.MidnightDuskColorScheme
import com.novelrealm.mobile.core.designsystem.colorscheme.night.NordColorScheme
import com.novelrealm.mobile.core.designsystem.colorscheme.night.TakoColorScheme
import com.novelrealm.mobile.core.designsystem.colorscheme.night.TokyoNightColorScheme
import com.novelrealm.mobile.core.designsystem.colorscheme.pastel.CatppuccinColorScheme
import com.novelrealm.mobile.core.designsystem.colorscheme.pastel.LavenderColorScheme
import com.novelrealm.mobile.core.designsystem.colorscheme.pastel.StrawberryColorScheme
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.tonal.seedColorScheme

private val palettes = mapOf(
    ThemePalette.DEFAULT to TachiyomiColorScheme,
    ThemePalette.CATPPUCCIN to CatppuccinColorScheme,
    ThemePalette.GREEN_APPLE to GreenAppleColorScheme,
    ThemePalette.LAVENDER to LavenderColorScheme,
    ThemePalette.MIDNIGHT_DUSK to MidnightDuskColorScheme,
    ThemePalette.NORD to NordColorScheme,
    ThemePalette.STRAWBERRY_DAIQUIRI to StrawberryColorScheme,
    ThemePalette.TAKO to TakoColorScheme,
    ThemePalette.TEALTURQUOISE to TealTurqoiseColorScheme,
    ThemePalette.TIDAL_WAVE to TidalWaveColorScheme,
    ThemePalette.YINYANG to YinYangColorScheme,
    ThemePalette.YOTSUBA to YotsubaColorScheme,
    ThemePalette.TOKYONIGHT to TokyoNightColorScheme,
    ThemePalette.MONOCHROME to MonochromeColorScheme,
)

/** The palette of [theme], the default one for a theme drawn from the phone or from a banner. */
internal fun fixedColorScheme(theme: ThemePalette, dark: Boolean): ColorScheme =
    (palettes[theme] ?: TachiyomiColorScheme).let { if (dark) it.darkScheme else it.lightScheme }

@Composable
internal fun themeColorScheme(appearance: NrAppearance): ColorScheme {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current

    return remember(context, configuration, appearance) { resolvedColorScheme(context, appearance) }
}

private fun resolvedColorScheme(context: Context, appearance: NrAppearance): ColorScheme {
    val choice = appearance.choice
    val dynamic = choice.theme == ThemePalette.MONET && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val scheme = when {
        dynamic ->
            if (appearance.dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        choice.theme == ThemePalette.BANNER && choice.seed != null -> seedColorScheme(choice.seed, appearance.dark)
        else -> fixedColorScheme(choice.theme, appearance.dark)
    }

    val dressed = if (appearance.dark && choice.pureBlack) scheme.pureBlack(dynamic) else scheme

    return if (appearance.darkRoom) dressed.room() else dressed
}
