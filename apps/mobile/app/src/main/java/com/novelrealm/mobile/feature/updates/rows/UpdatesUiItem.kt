// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/updates/UpdatesUiItem.kt.
// Modified for Novel Realm: manga renamed novel; drawn with the design kit and the row of main's UpdatesList; the
// progress as the share of the chapter read rather than a page; the taps reported as one UpdatesRowTap.
package com.novelrealm.mobile.feature.updates.rows

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.download.listing.downloadIndication
import com.novelrealm.mobile.core.data.novel.fetchable
import com.novelrealm.mobile.core.data.updates.UpdatesWithRelations
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.row.ListGroupHeader
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrNovelGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.spacing.padding
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.ContentAlpha
import com.novelrealm.mobile.core.ui.date.LocalDay
import com.novelrealm.mobile.core.ui.date.relativeDayLabel
import com.novelrealm.mobile.core.ui.download.ChapterDownloadIndicator
import com.novelrealm.mobile.core.ui.download.ChapterDownloadTap
import com.novelrealm.mobile.core.ui.novel.COVER_RATIO_SQUARE
import com.novelrealm.mobile.core.ui.novel.CoverFrame
import com.novelrealm.mobile.core.ui.novel.NovelCover
import com.novelrealm.mobile.core.ui.novel.chapterDisplayTitle
import java.time.Instant

/** The updates under the header of the day they were found, a tap opening one and a long press selecting it. */
internal fun LazyListScope.updatesUiItems(models: List<UpdatesUiModel>, selectionMode: Boolean, localDay: LocalDay,
    onTap: (UpdatesRowTap) -> Unit) {
    items(models, key = { it.key }, contentType = { if (it is UpdatesUiModel.Header) "header" else "item" }) { model ->
        when (model) {
            is UpdatesUiModel.Header -> ListGroupHeader(relativeDayLabel(Instant.ofEpochMilli(
                model.dateFetch.toEpochMilliseconds()), localDay).resolve(), Modifier.animateItem())
            is UpdatesUiModel.Item -> UpdatesUiItem(model.item, selectionMode, onTap, Modifier.animateItem())
        }
    }
}

/** A tap on a row of Updates. */
sealed interface UpdatesRowTap {
    data class Open(val update: UpdatesWithRelations) : UpdatesRowTap
    data class Cover(val novelId: Long) : UpdatesRowTap

    /** [selected] is what the row becomes; a long press selects the rows between it and the selection. */
    data class Select(val chapterId: Long, val selected: Boolean, val fromLongPress: Boolean) : UpdatesRowTap

    data class Download(val chapterId: Long, val tap: ChapterDownloadTap) : UpdatesRowTap
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UpdatesUiItem(item: UpdatesItem, selectionMode: Boolean, onTap: (UpdatesRowTap) -> Unit,
    modifier: Modifier = Modifier) {
    val update = item.update
    val haptics = rememberNrHaptics()
    val colors = MaterialTheme.colorScheme
    val alpha = if (update.read) ContentAlpha.DISABLED else 1f

    Row(modifier.background(if (item.selected) colors.secondaryContainer else colors.background)
        .combinedClickable(onLongClick = {
            onTap(UpdatesRowTap.Select(update.chapterId, !item.selected, fromLongPress = true))
            haptics.longPress()
        }) {
            onTap(if (selectionMode) UpdatesRowTap.Select(update.chapterId, !item.selected, fromLongPress = false)
                else UpdatesRowTap.Open(update))
        }.height(NrSize.row).padding(horizontal = MaterialTheme.padding.medium),
        verticalAlignment = Alignment.CenterVertically) {
        NovelCover(update.coverData.fetchable(), null,
            Modifier.padding(vertical = NrNovelGeometry.coverInset).fillMaxHeight()
            .clip(NrShape.tiny).clickable(enabled = !selectionMode, role = Role.Button,
                onClickLabel = stringResource(R.string.common_open_novel)) {
                onTap(UpdatesRowTap.Cover(update.novelId))
            }, CoverFrame(COVER_RATIO_SQUARE, NrShape.tiny, fallbackTitle = update.novelTitle,
                artworkKey = update.novelId.toString()))

        Column(Modifier.padding(horizontal = MaterialTheme.padding.medium).weight(1f)) {
            NrText(NrTextRole.Secondary, update.novelTitle,
                options = NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = colors.onSurface.copy(alpha = alpha)))
            UpdateChapterLine(update, alpha)
        }

        ChapterDownloadIndicator(downloadIndication(item.downloadState), enabled = !selectionMode,
            onTap = { onTap(UpdatesRowTap.Download(update.chapterId, it)) })
    }
}

@Composable
private fun UpdateChapterLine(update: UpdatesWithRelations, alpha: Float) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodySmall
    val progress = update.position.percentRead(update.blockCount, update.read)

    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!update.read) {
            NrIcon(NrIconSpec(Icons.Filled.Circle, stringResource(R.string.common_unread_state)),
                Modifier.padding(end = NrSpace.xs).size(NrNovelGeometry.unreadDot), tint = colors.primary)
        }

        if (update.bookmark) {
            NrIcon(NrIconSpec(Icons.Filled.Bookmark, stringResource(R.string.updates_bookmarked_state)),
                Modifier.padding(end = NrSpace.hair).size(NrNovelGeometry.bookmarkMark), tint = colors.primary)
        }

        NrText(NrTextRole.Inherit, chapterDisplayTitle(update.chapterName, update.chapterNumber).resolve(),
            Modifier.weight(1f, fill = false),
            NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis, style = style,
                color = colors.onSurface.copy(alpha = alpha)))

        if (progress != null) {
            NrText(NrTextRole.Inherit, stringResource(R.string.updates_progress_label, progress),
                options = NrTextOptions(maxLines = 1, style = style,
                    color = colors.onSurface.copy(alpha = ContentAlpha.DISABLED)))
        }
    }
}
