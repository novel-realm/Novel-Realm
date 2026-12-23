package com.novelrealm.mobile.feature.profile.ownshelf

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.novel.CoverFrame
import com.novelrealm.mobile.core.ui.novel.NovelCover
import com.novelrealm.mobile.feature.profile.content.OnlyYouNotice
import com.novelrealm.mobile.feature.profile.pager.ProfileTabArgs

private const val MOSAIC_SIDE = 2

/** The member's own shelves, the categories of the library on the phone, as tiles of their first covers. */
@Composable
fun OwnShelvesPanel(args: ProfileTabArgs, modifier: Modifier = Modifier,
    viewModel: OwnShelvesViewModel = viewModel(factory = OwnShelvesViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val grid = rememberLazyGridState()
    val padding = args.contentPadding

    val onAction = viewModel::onAction

    SideEffect(Unit) { onAction(OwnShelvesAction.Load) }
    LaunchedEffect(args.scrollToTop, grid) { args.scrollToTop.collect { grid.animateScrollToItem(0) } }

    if (!state.isLoading && state.shelves.isEmpty()) {
        Column(modifier) {
            args.edges.onShow?.let { OnlyYouNotice(it) }
            EmptyScreen(stringResource(R.string.library_shelf_manager_empty), Modifier.padding(padding))
        }

        return
    }

    LazyVerticalGrid(GridCells.Adaptive(NrSize.gridMin + NrSpace.xxl), modifier.fillMaxSize(), grid,
        PaddingValues(start = NrSpace.lg, top = if (args.onlyYou) NrSpace.none else NrSpace.lg, end = NrSpace.lg,
            bottom = padding.calculateBottomPadding() + NrSpace.lg),
        verticalArrangement = Arrangement.spacedBy(NrSpace.lg),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        args.edges.onShow?.let { show ->
            item(key = "only-you", span = { GridItemSpan(maxLineSpan) }) { OnlyYouNotice(show, start = NrSpace.none) }
        }

        items(state.shelves, key = { it.id }) { shelf -> ShelfTile(shelf) }
    }
}

@Composable
private fun ShelfTile(shelf: OwnShelf) {
    val name = shelf.name ?: stringResource(R.string.library_default_shelf_label)

    Column(verticalArrangement = Arrangement.spacedBy(NrSpace.xs)) {
        ShelfMosaic(shelf, name)
        NrText(NrTextRole.Item, name, Modifier.padding(top = NrSpace.xs))
        NrText(NrTextRole.Meta, pluralStringResource(R.plurals.profile_showcase_novel_count, shelf.novelCount,
            shelf.novelCount))
    }
}

@Composable
private fun ShelfMosaic(shelf: OwnShelf, name: String) {
    val covers = shelf.covers

    if (covers.size < MOSAIC_SIDE * MOSAIC_SIDE) {
        val first = covers.firstOrNull()

        NovelCover(first?.cover, null, Modifier.fillMaxWidth(), CoverFrame(fallbackTitle = name, artworkKey = name))

        return
    }

    Column(Modifier.fillMaxWidth().aspectRatio(NrLayout.coverRatio).clip(NrShape.medium).clearAndSetSemantics {},
        verticalArrangement = Arrangement.spacedBy(NrLayout.gridGap)) {
        covers.chunked(MOSAIC_SIDE).forEach { line ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(NrLayout.gridGap)) {
                line.forEach { cover ->
                    NovelCover(cover.cover, null, Modifier.weight(1f).fillMaxSize(), CoverFrame(
                        ratio = NrLayout.coverRatio, artworkKey = cover.novelId.toString()))
                }
            }
        }
    }
}
