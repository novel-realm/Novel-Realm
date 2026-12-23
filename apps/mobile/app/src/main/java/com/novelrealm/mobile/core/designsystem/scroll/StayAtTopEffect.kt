package com.novelrealm.mobile.core.designsystem.scroll

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect

/**
 * Keeps the top of [list] in sight each time [change], what tells its rows apart, is another. A lazy list follows its
 * first row by default: at the top, a row that arrives or rises above it would stay hidden, and one sinking below the
 * others would carry the list along to the middle. Further down, the first row shown stays in place.
 */
@Composable
fun StayAtTopEffect(list: LazyListState, change: Any?) {
    SideEffect(change) {
        if (list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0) list.requestScrollToItem(0)
    }
}
