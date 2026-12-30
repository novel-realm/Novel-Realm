package com.novelrealm.mobile.core.designsystem.reveal

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

/** Bring the selected control into view with its row's horizontal inset on either side. */
@Composable
internal fun Modifier.revealedWhen(chosen: Boolean, inset: Dp = NrSpace.none): Modifier {
    if (!chosen) return this

    val reveal = remember { BringIntoViewRequester() }
    val margin = with(LocalDensity.current) { inset.toPx() }
    var size by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(size, margin) {
        if (size != IntSize.Zero) {
            reveal.bringIntoView(Rect(-margin, 0f, size.width + margin, size.height.toFloat()))
        }
    }

    return bringIntoViewRequester(reveal).onSizeChanged { size = it }
}

/**
 * A lazy row that shows its [chosen] item: it stands there as soon as it opens, then scrolls to it each time the choice
 * moves. Nothing moves while the choice is not known, null.
 */
@Composable
internal fun rememberChosenInView(chosen: Int?): LazyListState {
    val state = rememberLazyListState()
    var placed by remember { mutableStateOf(false) }

    LaunchedEffect(chosen) {
        if (chosen != null) state.reveal(chosen, scrolling = placed)

        placed = chosen != null
    }

    return state
}

private suspend fun LazyListState.reveal(index: Int, scrolling: Boolean) {
    if (index !in 0..<layoutInfo.totalItemsCount) return

    if (layoutInfo.visibleItemsInfo.none { it.index == index }) scrollToItem(maxOf(0, index - 1))

    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return scrollToItem(index)
    val past = item.offset + item.size - (layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding)
    val distance = minOf(item.offset, maxOf(0, past)).toFloat()

    if (scrolling) animateScrollBy(distance) else scrollBy(distance)
}
