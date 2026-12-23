// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.luminance
import com.novelrealm.mobile.core.designsystem.color.NrColors
import com.novelrealm.mobile.core.designsystem.colorscheme.system.PaletteOptions
import com.novelrealm.mobile.core.designsystem.colorscheme.system.fixedColorScheme
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.motion.platformMotion

@Immutable
data class NrAppearance(val dark: Boolean, val motion: NrMotion,
    val choice: PaletteOptions = PaletteOptions(), private val scheme: ColorScheme? = null) {
    val colors = NrColors(dark, scheme ?: fixedColorScheme(choice.theme, dark))

    internal fun resolved(scheme: ColorScheme) = copy(scheme = scheme)

    /**
     * This appearance in the dark, for the rooms that are always dark: the colours a theme resolved in the light are
     * dropped, so that the dark theme resolves its own instead of keeping a light ink on a dark room.
     */
    fun inTheDark(): NrAppearance = copy(dark = true, scheme = null)
}

@Composable
@ReadOnlyComposable
internal fun materialDark(): Boolean {
    val scheme = MaterialTheme.colorScheme

    return scheme.surface.luminance() < scheme.onSurface.luminance()
}

@Composable
internal fun materialAppearance(): NrAppearance {
    val dark = materialDark()
    val scheme = MaterialTheme.colorScheme
    val motion = platformMotion()

    return remember(scheme, dark, motion) { NrAppearance(dark, motion).resolved(scheme) }
}

@Composable
internal fun materialColors(): NrColors = materialAppearance().colors
