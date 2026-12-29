package com.novelrealm.mobile.core.designsystem.color

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens
import com.novelrealm.mobile.core.designsystem.theme.materialDark

/**
 * The fill of what stands raised on a sheet or on the page, such as a field, a round button or a badge. In the light
 * the highest container of a palette is often the colour of the sheet itself: the ink shades it there.
 */
@Composable
@ReadOnlyComposable
internal fun raisedColor(): Color {
    val colors = MaterialTheme.colorScheme

    return if (materialDark()) colors.surfaceContainerHighest
        else colors.onSurface.copy(alpha = NrSharedTokens.Opacity.hover)
}
