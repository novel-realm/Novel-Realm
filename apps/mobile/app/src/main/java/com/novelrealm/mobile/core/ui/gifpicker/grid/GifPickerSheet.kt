package com.novelrealm.mobile.feature.reader.gif.grid

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.core.designsystem.lift.rememberNrLiftState
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeleton
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonPattern
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetHandle
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.R
import com.novelrealm.mobile.feature.reader.gif.picker.GifPickerAction
import com.novelrealm.mobile.feature.reader.gif.picker.GifPickerContent
import com.novelrealm.mobile.feature.reader.gif.picker.GifPickerUiState
import com.novelrealm.mobile.feature.reader.gif.picker.GifShelf
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The content of the GIF sheet: its handle, the search, the chips and, under them, one page per chip, which a swipe
 * moves between as a tap on a chip does. A typed query shows its results in place of the pages. The sheet has no way
 * back of its own: it closes on a drag down, a tap above it, or Back.
 */
@Composable
internal fun GifPickerSheet(uiState: GifPickerUiState, onAction: (GifPickerAction) -> Unit,
    modifier: Modifier = Modifier, owner: NrAppearance = materialAppearance()) {
    val lift = rememberNrLiftState()
    val events = remember(lift, onAction) { GifTileEvents(lift, onAction) }
    // Made again when the query empties, on the shelf the view model is on by then.
    val pager = if (uiState.searching) null else rememberPagerState(uiState.shelf.ordinal) { GifShelf.entries.size }
    val scope = rememberCoroutineScope()

    Column(modifier.fillMaxWidth()) {
        NrSheetHandle()
        GifSearchField(uiState.query, { onAction(GifPickerAction.ChangeQuery(it)) },
            Modifier.padding(horizontal = NrSpace.md))
        GifShelves(pager?.let { GifShelf.entries[it.currentPage] }, uiState.favorites.size) { shelf ->
            if (pager == null) {
                onAction(GifPickerAction.SelectShelf(shelf))
            } else {
                scope.launch { pager.animateScrollToPage(shelf.ordinal) }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (pager == null) owner.PickerResults(uiState, events) else owner.ShelfPages(pager, uiState, events)

            uiState.notice?.let { notice ->
                NrSnackbarHost(NrNoticeQueue(listOf(NrNotice("favorite/$notice", notice))) { _, _ ->
                    onAction(GifPickerAction.NoticeShown)
                }, Modifier.align(Alignment.BottomCenter))
            }
        }
    }

    owner.GifLiftMenu(uiState, lift, onAction)
}

/**
 * One page per shelf. The view model is asked for a shelf once the pager settles on it, so that a swipe, or a tap that
 * passes over several pages, loads only the shelf it stops on; a page it passes over shows that shelf loading. A
 * lifted GIF holds the pages still, as its finger slides onto its menu.
 */
@Composable
private fun NrAppearance.ShelfPages(pager: PagerState, uiState: GifPickerUiState, events: GifTileEvents) {
    val appearance = this
    val focusManager = LocalFocusManager.current
    val shown by rememberUpdatedState(uiState.selectedShelf)
    val onAction by rememberUpdatedState(events.onAction)

    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.map { GifShelf.entries[it] }.filter { it != shown }.collect { shelf ->
            focusManager.clearFocus()
            onAction(GifPickerAction.SelectShelf(shelf))
        }
    }

    // The view model moves the shelf alone when the picker opens again, back on the trending GIFs.
    LaunchedEffect(pager, uiState.selectedShelf) {
        val shelf = uiState.selectedShelf

        if (shelf != null && !pager.isScrollInProgress && pager.settledPage != shelf.ordinal) {
            pager.scrollToPage(shelf.ordinal)
        }
    }

    HorizontalPager(pager, Modifier.fillMaxSize(), verticalAlignment = Alignment.Top,
        userScrollEnabled = events.lift.lifted == null) { page ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            appearance.PickerResults(uiState.pageOf(GifShelf.entries[page]), events)
        }
    }
}

@Composable
private fun NrAppearance.PickerResults(uiState: GifPickerUiState, events: GifTileEvents) {
    val appearance = this

    when (uiState.content) {
        GifPickerContent.LOADING -> NrSkeleton(NrSkeletonPattern.MediaGrid, owner = appearance)
        GifPickerContent.ERROR -> EmptyScreen(uiState.error?.resolve().orEmpty(),
            actionLabel = stringResource(R.string.common_retry),
            onAction = { events.onAction(GifPickerAction.Retry) })
        GifPickerContent.EMPTY -> EmptyScreen(stringResource(R.string.reader_gif_empty))
        GifPickerContent.NO_FAVORITES -> EmptyScreen(stringResource(R.string.reader_gif_favorite_hint))
        // Each chip opens its grid at the top.
        GifPickerContent.GRID -> key(uiState.selectedShelf) { appearance.GifGrid(uiState, events) }
    }
}
