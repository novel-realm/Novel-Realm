// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/download/DownloadQueueList.kt and
// DownloadQueueItem.kt (with its menu, DownloadQueueItemMenu).
// Modified for Novel Realm: one list dragged with the design kit's reorder, a drop reporting the order on screen as
// Mihon's does; a chapter is one request, so its bar runs while it downloads and fills once done; a row whose site
// asked the queue to wait says until when, which Mihon lacks.
package com.novelrealm.mobile.feature.download.queue

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.elevation.NrElevation
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenu
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuSpec
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgress
import com.novelrealm.mobile.core.designsystem.reorder.NrReorderState
import com.novelrealm.mobile.core.designsystem.reorder.rememberNrReorderState
import com.novelrealm.mobile.core.designsystem.reorder.reorderHandle
import com.novelrealm.mobile.core.designsystem.reorder.reorderableItem
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.padding
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceRole
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.date.rememberDatePatterns
import java.time.Instant
import java.time.ZoneId

/**
 * Where a row of the queue sits, which decides the moves its menu offers, whether a drag holds it, and the [handle]
 * that picks it up.
 */
private data class QueueRowPlace(val first: Boolean, val last: Boolean, val dragged: Boolean,
    val handle: Modifier = Modifier)

/** The queue, each row dragged by its handle; a drop reports the new order. */
@Composable
internal fun DownloadQueueList(rows: List<QueueRow>, list: LazyListState, onAction: (DownloadQueueAction) -> Unit) {
    val drawn = remember { arrayOfNulls<NrReorderState<QueueRow>>(1) }

    // As Mihon's, the drop reports the order on screen: a chapter may finish while a row is held, so the indices of
    // the drag no longer match the queue's own rows.
    val reorder = rememberNrReorderState(rows, list, QueueRow::chapterId) { _, _ ->
        drawn[0]?.let { state -> onAction(DownloadQueueAction.Reorder(state.items.map { it.chapterId })) }
    }

    SideEffect { drawn[0] = reorder }

    val shown = reorder.items

    LazyColumn(Modifier.fillMaxSize(), state = list) {
        itemsIndexed(shown, key = { _, row -> row.chapterId }) { index, row ->
            val key = row.chapterId
            val place = QueueRowPlace(index == 0, index == shown.lastIndex, reorder.dragged == key,
                Modifier.reorderHandle(reorder, key))

            DownloadQueueItem(row, place, onAction, Modifier.reorderableItem(this, reorder, key))
        }
    }
}

/** A chapter of the queue: a handle to drag it, the novel and the chapter, the progress, and its menu. */
@Composable
private fun DownloadQueueItem(row: QueueRow, place: QueueRowPlace, onAction: (DownloadQueueAction) -> Unit,
    modifier: Modifier = Modifier) {
    val spec = if (place.dragged) NrSurfaceSpec(NrSurfaceRole.Raised, NrShape.none, NrElevation.modal)
    else NrSurfaceSpec(NrSurfaceRole.Canvas, NrShape.none)

    NrSurface(spec, modifier) {
        Row(Modifier.padding(start = MaterialTheme.padding.small, end = MaterialTheme.padding.extraSmall),
            verticalAlignment = Alignment.CenterVertically) {
            NrIcon(NrIconSpec(Icons.Rounded.DragHandle, stringResource(R.string.download_queue_move_description)),
                place.handle.padding(MaterialTheme.padding.small))
            Column(Modifier.weight(1f).padding(vertical = MaterialTheme.padding.small),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall)) {
                QueueItemTitle(row)
                NrText(NrTextRole.Detail, row.chapterTitle.resolve(),
                    options = NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis))
                SitePauseLine(row)
                QueueItemProgress(row)
            }

            QueueItemMenu(row, place, onAction)
        }
    }
}

@Composable
private fun QueueItemTitle(row: QueueRow) {
    Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)) {
        NrText(NrTextRole.Secondary, row.novelTitle, Modifier.weight(1f),
            NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis))

        if (row.state == Download.State.ERROR) {
            NrText(NrTextRole.Detail, stringResource(R.string.download_queue_error_label),
                options = NrTextOptions(color = MaterialTheme.colorScheme.error))
        }
    }
}

/** The time the chapter's site asked the queue to wait until, from its Retry-After, while the chapter waits. */
@Composable
private fun SitePauseLine(row: QueueRow) {
    if (row.state != Download.State.QUEUE || row.waitsUntil <= System.currentTimeMillis()) return

    val patterns = rememberDatePatterns()
    val time = remember(row.waitsUntil, patterns) {
        patterns.time.format(Instant.ofEpochMilli(row.waitsUntil).atZone(ZoneId.systemDefault()))
    }

    NrText(NrTextRole.Detail, stringResource(R.string.download_queue_site_wait_message, time),
        options = NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant))
}

@Composable
private fun QueueItemProgress(row: QueueRow) {
    val bar = Modifier.fillMaxWidth().padding(top = MaterialTheme.padding.extraSmall)

    when (row.state) {
        Download.State.DOWNLOADING -> NrProgress(null, bar)
        Download.State.DOWNLOADED -> NrProgress({ 1f }, bar)
        else -> NrProgress({ 0f }, bar)
    }
}

/** Mihon's menu of a row: move it or its series to either end, cancel it or its series. */
@Composable
private fun QueueItemMenu(row: QueueRow, place: QueueRowPlace, onAction: (DownloadQueueAction) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val entry = { label: String, action: DownloadQueueAction ->
        NrMenuItemSpec(label, {
            expanded = false
            onAction(action)
        })
    }

    val entries = listOfNotNull(
        entry(stringResource(R.string.download_queue_move_first_label), DownloadQueueAction.Move(row.chapterId, true))
            .takeUnless { place.first },
        entry(stringResource(R.string.download_queue_move_series_up_label),
            DownloadQueueAction.MoveSeries(row.novelId, true)),
        entry(stringResource(R.string.download_queue_move_last_label), DownloadQueueAction.Move(row.chapterId, false))
            .takeUnless { place.last },
        entry(stringResource(R.string.download_queue_move_series_down_label),
            DownloadQueueAction.MoveSeries(row.novelId, false)),
        entry(stringResource(R.string.common_cancel), DownloadQueueAction.Cancel(row.chapterId)),
        entry(stringResource(R.string.download_queue_cancel_series_label),
            DownloadQueueAction.CancelSeries(row.novelId)),
    )

    Box {
        NrMenu(NrMenuSpec(expanded, entries), { expanded = false }) {
            NrIconButton(NrIconButtonSpec(stringResource(R.string.common_more_options_description),
                Icons.Rounded.MoreVert), { expanded = true })
        }
    }
}
