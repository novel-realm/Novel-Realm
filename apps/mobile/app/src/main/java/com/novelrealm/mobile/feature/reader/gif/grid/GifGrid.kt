package com.novelrealm.mobile.feature.reader.gif.grid

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect
import com.novelrealm.mobile.core.ui.paging.NextPageFooter
import com.novelrealm.mobile.feature.reader.gif.picker.GifPickerAction
import com.novelrealm.mobile.feature.reader.gif.picker.GifPickerUiState

private const val GRID_COLUMNS = 2
private const val LOADING_MORE_KEY = "loading-more"
private const val GIF_CONTENT = "gif"

/**
 * The GIFs in two columns of a masonry, each at its own proportions. The lazy grid composes only the tiles on screen,
 * and a tile animates only while it shows, so only what is on screen animates.
 */
@Composable
internal fun NrAppearance.GifGrid(uiState: GifPickerUiState, events: GifTileEvents, modifier: Modifier = Modifier) {
    val gridState = rememberLazyStaggeredGridState()
    val appearance = this

    if (uiState.canLoadMore) {
        LoadMoreEffect(gridState) { events.onAction(GifPickerAction.LoadMore) }
    }

    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(GRID_COLUMNS),
        state = gridState,
        contentPadding = PaddingValues(start = NrSpace.md, end = NrSpace.md, bottom = NrSpace.md),
        horizontalArrangement = Arrangement.spacedBy(NrLayout.gridGap),
        verticalItemSpacing = NrLayout.gridGap,
        modifier = modifier.fillMaxSize(),
    ) {
        itemsIndexed(uiState.shownGifs, key = { _, gif -> gif.id }, contentType = { _, _ -> GIF_CONTENT }) {
            position, gif ->
            GifCell(GifTile(gif, uiState.isFavorite(gif), position), events, appearance)
        }

        if (uiState.nextPage.showFooter) {
            item(key = LOADING_MORE_KEY, span = StaggeredGridItemSpan.FullLine) {
                NextPageFooter(uiState.nextPage, { events.onAction(GifPickerAction.RetryMore) }, owner = appearance)
            }
        }
    }
}
