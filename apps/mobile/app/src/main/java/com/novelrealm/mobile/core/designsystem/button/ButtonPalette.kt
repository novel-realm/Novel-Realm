package com.novelrealm.mobile.core.designsystem.button

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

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
