package com.novelrealm.mobile.core.ui.paging

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/** How many items before the last one the next page is asked for, so that it arrives before the reader gets there. */
private const val PREFETCH_DISTANCE = 4

/** Asks for the next page once the list shows one of its last items. */
@Composable
@NonRestartableComposable
fun LoadMoreEffect(listState: LazyListState, onLoadMore: () -> Unit) = LoadMoreEffect(listState, null, onLoadMore)

/** Asks for the next page once the list shows one of its last items, and again whenever [key] changes there. */
@Composable
fun LoadMoreEffect(listState: LazyListState, key: Any?, onLoadMore: () -> Unit) = LoadMoreEffect(onLoadMore, key) {
    val layout = listState.layoutInfo
    isNearEnd(lastVisible = layout.visibleItemsInfo.lastOrNull()?.index, total = layout.totalItemsCount)
}

/** Asks for the next page once the grid shows one of its last items. */
@Composable
@NonRestartableComposable
fun LoadMoreEffect(gridState: LazyGridState, onLoadMore: () -> Unit) =
    LoadMoreEffect(gridState, 0, onLoadMore = onLoadMore)

/** A page can arrive while the grid still reports just the loading footer of the previous layout. */
@Composable
fun LoadMoreEffect(gridState: LazyGridState, itemCount: Int, key: Int = itemCount, onLoadMore: () -> Unit) =
    LoadMoreEffect(onLoadMore, key) {
        val layout = gridState.layoutInfo
        val total = maxOf(itemCount, layout.totalItemsCount)

        isNearEnd(lastVisible = layout.visibleItemsInfo.lastOrNull()?.index, total = total)
    }

@Composable
fun LoadMoreEffect(gridState: LazyStaggeredGridState, onLoadMore: () -> Unit) = LoadMoreEffect(onLoadMore) {
    val layout = gridState.layoutInfo
    isNearEnd(lastVisible = layout.visibleItemsInfo.maxOfOrNull { it.index }, total = layout.totalItemsCount)
}

@Composable
private fun LoadMoreEffect(onLoadMore: () -> Unit, key: Any? = null, nearEnd: () -> Boolean) {
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    val currentNearEnd by rememberUpdatedState(nearEnd)
    val reachedEnd by remember { derivedStateOf { currentNearEnd() } }
    SideEffect(reachedEnd, key) { if (reachedEnd) currentOnLoadMore() }
}

private fun isNearEnd(lastVisible: Int?, total: Int): Boolean =
    total > 0 && lastVisible != null && lastVisible >= total - PREFETCH_DISTANCE
