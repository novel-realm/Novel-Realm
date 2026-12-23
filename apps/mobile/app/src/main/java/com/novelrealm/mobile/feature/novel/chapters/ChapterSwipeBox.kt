// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, the swipe of app/src/main/java/eu/kanade/presentation/manga/components/
// MangaChapterListItem.kt.
// Modified for Novel Realm: the kit's NrSwipeRow, as the novel page of main swiped its rows; the swipes kept while
// chapters are selected, as Mihon's SwipeableActionsBox.
package com.novelrealm.mobile.feature.novel.chapters

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FileDownloadOff
import androidx.compose.material.icons.outlined.RemoveDone
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.designsystem.gesture.NrSwipeCommand
import com.novelrealm.mobile.core.designsystem.gesture.NrSwipeRow
import com.novelrealm.mobile.core.designsystem.gesture.NrSwipeSpec
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrNovelGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.preference.library.LibraryPreferences.ChapterSwipe
import com.novelrealm.mobile.core.ui.download.ChapterDownloadTap
import kotlin.math.abs

@Composable
internal fun ChapterSwipeBox(row: ChapterRowUiState, actions: ChapterRowActions, modifier: Modifier = Modifier) {
    val labels = SwipeLabels(
        markRead = stringResource(R.string.novel_chapter_mark_read_label),
        markUnread = stringResource(R.string.novel_chapter_mark_unread_label),
        addBookmark = stringResource(R.string.novel_chapter_add_bookmark_label),
        removeBookmark = stringResource(R.string.novel_chapter_remove_bookmark_label),
        download = stringResource(R.string.common_download),
        cancel = stringResource(R.string.common_cancel),
        delete = stringResource(R.string.common_delete),
    )

    val toEnd = row.command(row.swipes.toEnd, labels, actions)
    val toStart = row.command(row.swipes.toStart, labels, actions)
    val onDownload = { tap: ChapterDownloadTap -> actions.onDownload(row.chapter, tap) }

    if (toEnd == null && toStart == null) {
        Box(modifier) { ChapterLine(row, onDownload) }

        return
    }

    val spec = NrSwipeSpec(row.chapter.id, toEnd, toStart, activationDistance = NrNovelGeometry.chapterSwipeThreshold,
        background = { swipe, offset, threshold -> SwipeBackground(swipe, offset, threshold) })

    NrSwipeRow(spec, modifier) { ChapterLine(row, onDownload) }
}

private data class SwipeLabels(val markRead: String, val markUnread: String, val addBookmark: String,
    val removeBookmark: String, val download: String, val cancel: String, val delete: String)

private fun ChapterRowUiState.command(swipe: ChapterSwipe, labels: SwipeLabels, actions: ChapterRowActions):
    NrSwipeCommand? {
    val run = { actions.onSwipe(chapter, swipe) }

    return when (swipe) {
        ChapterSwipe.ToggleRead -> readCommand(labels, run)
        ChapterSwipe.ToggleBookmark -> bookmarkCommand(labels, run)
        ChapterSwipe.Download -> downloadCommand(labels, run)
        ChapterSwipe.Disabled -> null
    }
}

private fun ChapterRowUiState.readCommand(labels: SwipeLabels, run: () -> Unit) = if (read) {
    NrSwipeCommand(labels.markUnread, Icons.Outlined.RemoveDone, run)
} else {
    NrSwipeCommand(labels.markRead, Icons.Outlined.Check, run)
}

/** Mihon's download swipe: downloads the chapter, cancels it while it waits, deletes it once on the device. */
private fun ChapterRowUiState.downloadCommand(labels: SwipeLabels, run: () -> Unit) = when (downloadState) {
    null, Download.State.NOT_DOWNLOADED, Download.State.ERROR ->
        NrSwipeCommand(labels.download, Icons.Outlined.Download, run)
    Download.State.QUEUE, Download.State.DOWNLOADING ->
        NrSwipeCommand(labels.cancel, Icons.Outlined.FileDownloadOff, run)
    Download.State.DOWNLOADED -> NrSwipeCommand(labels.delete, Icons.Outlined.Delete, run)
}

private fun ChapterRowUiState.bookmarkCommand(labels: SwipeLabels, run: () -> Unit) = if (chapter.bookmark) {
    NrSwipeCommand(labels.removeBookmark, Icons.Outlined.BookmarkRemove, run)
} else {
    NrSwipeCommand(labels.addBookmark, Icons.Outlined.BookmarkAdd, run)
}

@Composable
private fun BoxScope.SwipeBackground(spec: NrSwipeSpec, offset: Float, threshold: Float) {
    if (offset == 0f) return

    val towardEnd = offset > 0f
    val command = if (towardEnd) spec.start else spec.end
    val colors = MaterialTheme.colorScheme
    val armed = abs(offset) >= threshold
    val color = if (armed) colors.primaryContainer else colors.surfaceContainerLowest
    val ink = if (armed) colors.onPrimaryContainer else colors.onSurface

    Box(Modifier.matchParentSize().background(color).padding(horizontal = NrSpace.lg),
        contentAlignment = if (towardEnd) Alignment.CenterStart else Alignment.CenterEnd) {
        command?.let { NrIcon(NrIconSpec(it.icon, null), tint = ink) }
    }
}
