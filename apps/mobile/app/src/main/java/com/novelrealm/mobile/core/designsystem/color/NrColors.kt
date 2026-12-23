// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.color

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Dark
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Light
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Opacity

@Immutable
class NrColors(dark: Boolean, scheme: ColorScheme) {
    val canvas = scheme.background
    val surface = scheme.surface
    val surfaceSubtle = scheme.surfaceVariant
    val surfaceRaised = scheme.surfaceContainerHigh
    val ink = scheme.onSurface
    val inkMuted = scheme.onSurfaceVariant
    val inkOnSubtle = scheme.onSurfaceVariant
    val outline = scheme.outlineVariant
    val outlineStrong = scheme.outline
    val successInk = if (dark) Dark.successInk else Light.successInk
    val successSurface = if (dark) Dark.successSurface else Light.successSurface
    val warningInk = if (dark) Dark.warningInk else Light.warningInk
    val warningSurface = if (dark) Dark.warningSurface else Light.warningSurface
    val dangerInk = scheme.error
    val dangerSurface = scheme.errorContainer
    val onDanger = scheme.onError
    val onAccentFill = scheme.onPrimary
    val onMedia = if (dark) Dark.onMedia else Light.onMedia
    val accentFill = scheme.primary
    val accentInk = scheme.primary
    val accentSoft = scheme.primary.copy(alpha = Opacity.pressed).compositeOver(scheme.surface)

    /**
     * The faint tint of a row that waits for its reader, such as an unread notification; its text keeps its contrast.
     */
    val accentWash = accentInk.copy(alpha = Opacity.hover).compositeOver(surface)
    val overlay = Color.Black.copy(alpha = Opacity.overlay)
    val scrim = Color.Black.copy(alpha = Opacity.scrim)
}
