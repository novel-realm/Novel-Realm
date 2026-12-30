package com.novelrealm.mobile.core.designsystem.button

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.theme.materialColors

private const val GLASS_ALPHA = 0.17f

internal data class ButtonPalette(val fill: Color, val label: Color)

/** The colours of a button are the ones Material gives it, as Mihon's, so that each theme draws it as in Mihon. */
internal fun ColorScheme.buttonPalette(kind: NrButtonKind): ButtonPalette = when (kind) {
    NrButtonKind.Primary -> ButtonPalette(primary, onPrimary)
    NrButtonKind.Secondary -> ButtonPalette(Color.Transparent, onSurface)
    NrButtonKind.Tonal -> ButtonPalette(secondaryContainer, onSecondaryContainer)
    NrButtonKind.Text -> ButtonPalette(Color.Transparent, primary)
    NrButtonKind.Destructive -> ButtonPalette(error, onError)
    NrButtonKind.DestructiveText -> ButtonPalette(Color.Transparent, error)
}

internal fun ColorScheme.dangerIconPalette() = ButtonPalette(errorContainer, onErrorContainer)

@Composable
internal fun ColorScheme.pillPalette(style: NrPillStyle): ButtonPalette = when (style) {
    NrPillStyle.Filled -> ButtonPalette(onBackground, background)
    NrPillStyle.Accent -> ButtonPalette(primary, onPrimary)
    NrPillStyle.Outlined, NrPillStyle.Ringed -> ButtonPalette(Color.Transparent, onBackground)
    NrPillStyle.AccentRing -> ButtonPalette(Color.Transparent, primary)
    NrPillStyle.Muted -> ButtonPalette(Color.Transparent, onSurfaceVariant)
    NrPillStyle.Danger -> ButtonPalette(error, onError)
    NrPillStyle.Overlay -> with(materialColors()) { ButtonPalette(overlay, onMedia) }
    NrPillStyle.Glass -> ButtonPalette(materialColors().onMedia.copy(alpha = GLASS_ALPHA), onBackground)
}

internal fun NrPillStyle.border(colors: ColorScheme): BorderStroke? {
    val strong = this == NrPillStyle.Ringed || this == NrPillStyle.AccentRing
    val ring = if (strong) colors.outline else colors.outlineVariant

    return BorderStroke(NrLayout.hairline, ring).takeUnless { filled }
}
