package com.novelrealm.mobile.feature.profile.shelf

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.novelrealm.client.model.SharedShelfResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.novel.CoverFrame
import com.novelrealm.mobile.core.ui.novel.NovelArtwork
import com.novelrealm.mobile.core.ui.novel.NovelCover
import com.novelrealm.mobile.feature.profile.pager.ProfileTabArgs

private const val MOSAIC_SIDE = 2

/** The shelves a member shares, as tiles of their first covers. */
@Composable
fun ProfileLibraryPanel(args: ProfileTabArgs, shelves: List<SharedShelfResponse>, modifier: Modifier = Modifier) {
    val grid = rememberLazyGridState()
    val padding = args.contentPadding
    LaunchedEffect(args.scrollToTop, grid) { args.scrollToTop.collect { grid.animateScrollToItem(0) } }

    LazyVerticalGrid(GridCells.Adaptive(NrSize.gridMin + NrSpace.xxl), modifier.fillMaxSize(), grid,
        PaddingValues(start = NrSpace.lg, top = NrSpace.lg, end = NrSpace.lg,
            bottom = padding.calculateBottomPadding() + NrSpace.lg),
        verticalArrangement = Arrangement.spacedBy(NrSpace.lg),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        items(shelves, key = { it.id }) { shelf ->
            ShelfTile(shelf) { args.navigation.open(SharedShelfRoute(args.member.memberId, shelf.id, shelf.name)) }
        }
    }
}

@Composable
private fun ShelfTile(shelf: SharedShelfResponse, open: () -> Unit) {
    val openLabel = stringResource(R.string.profile_showcase_shelf_open_description)
    Column(Modifier.clickable(role = Role.Button, onClickLabel = openLabel, onClick = open),
        verticalArrangement = Arrangement.spacedBy(NrSpace.xs)) {
        ShelfMosaic(shelf)
        NrText(NrTextRole.Item, shelf.name, Modifier.padding(top = NrSpace.xs))
        NrText(NrTextRole.Meta, pluralStringResource(R.plurals.profile_showcase_novel_count,
            shelf.novelCount.toInt(), shelf.novelCount))
    }
}

@Composable
private fun ShelfMosaic(shelf: SharedShelfResponse) {
    val covers = shelf.coverUrls.take(MOSAIC_SIDE * MOSAIC_SIDE)

    if (covers.size < MOSAIC_SIDE * MOSAIC_SIDE) {
        NovelCover(covers.firstOrNull(), null, Modifier.fillMaxWidth(), CoverFrame(fallbackTitle = shelf.name,
            artworkKey = shelf.name))

        return
    }

    Column(Modifier.fillMaxWidth().aspectRatio(NrLayout.coverRatio).clip(NrShape.medium).clearAndSetSemantics {},
        verticalArrangement = Arrangement.spacedBy(NrLayout.gridGap)) {
        covers.chunked(MOSAIC_SIDE).forEach { line ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(NrLayout.gridGap)) {
                line.forEach { url ->
                    NovelArtwork(url, null, Modifier.weight(1f).fillMaxHeight(), CoverFrame(shape = RectangleShape))
                }
            }
        }
    }
}

