// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/manga/components/
// MangaChapterListItem.kt.
// Modified for Novel Realm: the row of the novel page of main, ChapterLine, on the phone's chapter row; the share of
// the chapter read in place of Mihon's page number; no download indicator while the novel's source is missing.
@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.novelrealm.mobile.feature.novel.chapters

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.download.listing.downloadIndication
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrNovelGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.preference.chapter.ChapterSettings
import com.novelrealm.mobile.core.preference.library.LibraryPreferences.ChapterSwipe
import com.novelrealm.mobile.core.ui.download.ChapterDownloadIndicator
import com.novelrealm.mobile.core.ui.download.ChapterDownloadTap
import com.novelrealm.mobile.core.ui.novel.chapterDisplayTitle

private const val READ_ALPHA = 0.38f
private const val SECONDARY_ALPHA = 0.78f
private const val SUBTITLE_SEPARATOR = " · "

/**
 * A chapter as its row shows it: [title] by the novel's display mode, [dateLabel] its upload or fetch day, whether it
 * is [selected] while a selection is [selectionActive], the swipes of the list, where it stands in the downloads, and
 * whether it can be [downloadable] at all, which a novel whose source is missing cannot.
 */
data class ChapterRowUiState(
    val chapter: Chapter,
    val title: String,
    val dateLabel: String,
    val selected: Boolean,
    val selectionActive: Boolean,
    val swipes: ChapterSwipes,
    val downloadState: Download.State? = null,
    val downloadable: Boolean = true,
) {
    val read: Boolean get() = chapter.read

    /** Whether the site no longer lists the chapter, which the page shows only while it is downloaded. */
    val removed: Boolean get() = chapter.removedAt != null

    /** How far the chapter was read, while it is started and not finished. */
    val startedPercent: Int? get() = chapter.position.percentRead(chapter.blockCount, read)
}

/** Mihon's two swipes of a chapter row: toward the end of the row, and toward its start. */
data class ChapterSwipes(val toEnd: ChapterSwipe, val toStart: ChapterSwipe)

/**
 * What a row does: open its chapter, select it ([fromLongPress] selecting a range, as Mihon), run a swipe, or answer
 * a tap on its download indicator.
 */
data class ChapterRowActions(
    val onOpen: (Chapter) -> Unit,
    val onSelect: (chapter: Chapter, selected: Boolean, fromLongPress: Boolean) -> Unit,
    val onSwipe: (Chapter, ChapterSwipe) -> Unit,
    val onDownload: (Chapter, ChapterDownloadTap) -> Unit = { _, _ -> },
)

/** The title a chapter shows under the novel's display mode: its name, or its number alone. */
internal fun Novel.chapterTitle(chapter: Chapter): UiText {
    val byNumber = displayMode == ChapterSettings.CHAPTER_DISPLAY_NUMBER && chapter.isRecognizedNumber

    return chapterDisplayTitle(if (byNumber) "" else chapter.name, chapter.chapterNumber)
}

@Composable
internal fun ChapterRow(row: ChapterRowUiState, actions: ChapterRowActions, modifier: Modifier = Modifier) {
    val haptics = rememberNrHaptics()
    val readLabel = stringResource(if (row.read) R.string.novel_chapter_read_state else R.string.common_unread_state)
    val bookmarkLabel = stringResource(R.string.novel_chapter_bookmarked_state)
    val progressLabel = row.startedPercent?.let { stringResource(R.string.novel_chapter_progress_state, it) }
    val removedLabel = stringResource(R.string.novel_chapter_removed_state)
    val stateParts = listOfNotNull(readLabel, bookmarkLabel.takeIf { row.chapter.bookmark }, progressLabel,
        removedLabel.takeIf { row.removed }).joinToString(", ")
    val clickLabel = stringResource(if (row.selectionActive) R.string.common_select
        else R.string.novel_read_chapter_description)
    val longClickLabel = stringResource(if (row.selectionActive) R.string.novel_select_through_description
        else R.string.common_select)
    val input = modifier.combinedClickable(role = Role.Button, onClickLabel = clickLabel,
        onClick = {
            if (row.selectionActive) {
                actions.onSelect(row.chapter, !row.selected, false)
            } else {
                actions.onOpen(row.chapter)
            }
        },
        onLongClickLabel = longClickLabel,
        onLongClick = {
            haptics.longPress()
            actions.onSelect(row.chapter, !row.selected, true)
        }).semantics {
        stateDescription = stateParts

        if (row.selectionActive) selected = row.selected
    }

    ChapterSwipeBox(row, actions, input)
}

@Composable
internal fun ChapterLine(row: ChapterRowUiState, onDownload: (ChapterDownloadTap) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val background = if (row.selected) colors.secondaryContainer else colors.background
    val textAlpha = if (row.read) READ_ALPHA else 1f

    Row(Modifier.fillMaxWidth().background(background).padding(start = NrSpace.lg, end = NrSpace.sm),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = NrSpace.md),
            verticalArrangement = Arrangement.spacedBy(NrNovelGeometry.chapterLineGap)) {
            ChapterTitleLine(row, textAlpha)
            ChapterSubtitle(row)
        }

        if (row.downloadable) {
            ChapterDownloadIndicator(downloadIndication(row.downloadState), enabled = !row.selectionActive, onDownload)
        }
    }
}

/** Mihon's title line of a chapter: the unread dot, the bookmark, then the title. */
@Composable
private fun ChapterTitleLine(row: ChapterRowUiState, textAlpha: Float) {
    val colors = MaterialTheme.colorScheme

    Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.hair), verticalAlignment = Alignment.CenterVertically) {
        if (!row.read) {
            NrIcon(NrIconSpec(Icons.Filled.Circle, null),
                Modifier.padding(end = NrSpace.xs).size(NrNovelGeometry.unreadDot), tint = colors.primary)
        }

        if (row.chapter.bookmark) {
            NrIcon(NrIconSpec(Icons.Filled.Bookmark, null), Modifier.size(NrSize.iconCompact), tint = colors.primary)
        }

        NrText(NrTextRole.Secondary, row.title,
            options = NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = colors.onSurface.copy(alpha = textAlpha)))
    }
}

/** Mihon's line under a chapter's title: its date, how far it was read, whether its site removed it, and its group. */
@Composable
private fun ChapterSubtitle(row: ChapterRowUiState) {
    val color = MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.bodySmall
    val alpha = if (row.read) READ_ALPHA else SECONDARY_ALPHA
    val scanlator = row.chapter.scanlator?.takeIf { it.isNotBlank() }

    Row(verticalAlignment = Alignment.CenterVertically) {
        NrText(NrTextRole.Inherit, row.dateLabel,
            options = NrTextOptions(style = style, color = color.copy(alpha = alpha), maxLines = 1))

        row.startedPercent?.let {
            NrText(NrTextRole.Inherit, stringResource(R.string.novel_chapter_progress_short, it),
                options = NrTextOptions(style = style, color = color.copy(alpha = READ_ALPHA), maxLines = 1))
        }

        if (row.removed) {
            NrText(NrTextRole.Inherit, SUBTITLE_SEPARATOR + stringResource(R.string.novel_chapter_removed_state),
                options = NrTextOptions(style = style, color = color.copy(alpha = alpha), maxLines = 1,
                    overflow = TextOverflow.Ellipsis))
        }

        scanlator?.let {
            NrText(NrTextRole.Inherit, SUBTITLE_SEPARATOR + it,
                options = NrTextOptions(style = style, color = color.copy(alpha = alpha), maxLines = 1,
                    overflow = TextOverflow.Ellipsis))
        }
    }
}
