package com.novelrealm.mobile.feature.forge.over

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.tile.NrTileSize

private const val COLUMNS = 3
private val BARE_TOP = NrSpace.md + NrSpace.hair

/** The tiles of a sheet, three in a row on a phone, given the size at which they fill it; [titled] when in groups. */
@Composable
internal fun TileGrid(modifier: Modifier = Modifier, titled: Boolean = false, tiles: LazyGridScope.(DpSize) -> Unit) {
    val gap = NrSpace.md

    BoxWithConstraints(modifier) {
        val size = tileSize(maxWidth - NrSpace.xl * 2, gap)

        LazyVerticalGrid(GridCells.FixedSize(size.width),
            contentPadding = PaddingValues(NrSpace.xl, if (titled) NrSpace.xs else BARE_TOP, NrSpace.xl, NrSpace.hair),
            verticalArrangement = Arrangement.spacedBy(NrSpace.lg),
            horizontalArrangement = Arrangement.SpaceBetween) { tiles(size) }
    }
}

private fun tileSize(width: Dp, gap: Dp): DpSize {
    val whole = NrTileSize.styleInList
    val shown = minOf(whole.width, (width - gap * (COLUMNS - 1)) / COLUMNS)

    return DpSize(shown, whole.height * (shown / whole.width))
}
