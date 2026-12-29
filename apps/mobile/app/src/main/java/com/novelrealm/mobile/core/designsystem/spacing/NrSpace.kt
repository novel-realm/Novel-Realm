// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.spacing

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens

val NrSpace = NrSharedTokens.Space

val NrSize = NrSharedTokens.Size

object NrLayout {
    val tabBarHeight = 80.dp
    val gridGap = Padding.extraSmall
    val rowGap = Padding.small
    val rowPadding = PaddingValues(horizontal = NrSpace.lg, vertical = NrSpace.sm)
    val cardInset = NrSpace.lg
    val sectionGap = NrSpace.xxl
    val sheetInset = Padding.large
    val formWidth = 480.dp
    val sheetWidth = 460.dp
    const val coverRatio = 2f / 3f
    val hairline = 1.dp
    val focusStroke = 2.dp
    val resultPadding = 14.dp
    val logoPadding = 56.dp

    fun pageGutter(availableWidth: Dp): Dp = when {
        availableWidth >= 840.dp -> NrSpace.section
        availableWidth >= 600.dp -> NrSpace.xxl
        else -> NrSpace.lg
    }
}

/** Page gestures and selection effects have their own physical dimensions, independent of text scaling. */
object NrReadingGeometry {
    val quoteCover = 56.dp
    val quoteGap = 14.dp
    val quoteClearance = 200.dp
    val quoteLineGap = 28.dp
    val quoteCeiling = NrSize.twoLineRow
    val swipeThreshold = 96.dp
    val swipeTravel = 140.dp
    val touchedLineHalfHeight = 14.dp
    val glowSide = NrSpace.xl
    val glowBottom = 132.dp
    val glowTop = 40.dp
    val bloomStart = NrSpace.xl
    val bloomEnd = 220.dp
    val pageDistance = 64.dp
    val selectionBarDrop = 64.dp
    val sideColumn = 360.dp
    val widePage = 600.dp

    fun pageMargin(value: Int): Dp = value.coerceAtLeast(0).dp
}
