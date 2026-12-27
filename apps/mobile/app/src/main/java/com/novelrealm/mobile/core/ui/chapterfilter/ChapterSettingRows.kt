// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, the pages of app/src/main/java/eu/kanade/presentation/manga/
// ChapterSettingsDialog.kt.
// Modified for Novel Realm: the kit's rows, a tri-state filter told by the kit's FilterChoice.
package com.novelrealm.mobile.feature.novel.chapterfilter

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.chapterlookup.bookmarkedFilter
import com.novelrealm.mobile.core.data.chapterlookup.downloadedFilter
import com.novelrealm.mobile.core.data.chapterlookup.unreadFilter
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novelpage.ChapterFlagChange
import com.novelrealm.mobile.core.designsystem.settingsitem.FilterChoice
import com.novelrealm.mobile.core.designsystem.settingsitem.RadioItem
import com.novelrealm.mobile.core.designsystem.settingsitem.SortItem
import com.novelrealm.mobile.core.designsystem.settingsitem.TriStateItem
import com.novelrealm.mobile.core.preference.checkbox.TriStateFilter

/** Mihon's filters; the downloaded one is held at Include while the downloaded-only mode is on. */
@Composable
internal fun FilterPage(novel: Novel, downloadedOnly: Boolean, onChange: (ChapterFlagChange) -> Unit) {
    val downloaded: (FilterChoice) -> Unit = { next ->
        onChange(ChapterFlagChange.DownloadedFilter(next.flag(Novel.CHAPTER_SHOW_DOWNLOADED,
            Novel.CHAPTER_SHOW_NOT_DOWNLOADED)))
    }

    TriStateItem(stringResource(R.string.novel_chapter_filter_downloaded_label),
        novel.downloadedFilter(downloadedOnly).choice(), downloaded.takeUnless { downloadedOnly })

    TriStateItem(stringResource(R.string.novel_chapter_filter_unread_label), novel.unreadFilter.choice(), { next ->
        onChange(ChapterFlagChange.UnreadFilter(next.flag(Novel.CHAPTER_SHOW_UNREAD, Novel.CHAPTER_SHOW_READ)))
    })

    TriStateItem(stringResource(R.string.novel_chapter_filter_bookmarked_label), novel.bookmarkedFilter.choice(),
        { next ->
            onChange(ChapterFlagChange.BookmarkFilter(next.flag(Novel.CHAPTER_SHOW_BOOKMARKED,
                Novel.CHAPTER_SHOW_NOT_BOOKMARKED)))
        })
}

@Composable
internal fun SortPage(novel: Novel, onChange: (ChapterFlagChange) -> Unit) {
    listOf(
        R.string.novel_chapter_sort_source_label to Novel.CHAPTER_SORTING_SOURCE,
        R.string.novel_chapter_sort_number_label to Novel.CHAPTER_SORTING_NUMBER,
        R.string.novel_chapter_sort_upload_label to Novel.CHAPTER_SORTING_UPLOAD_DATE,
        R.string.novel_chapter_sort_title_label to Novel.CHAPTER_SORTING_ALPHABET,
    ).forEach { (label, mode) ->
        SortItem(stringResource(label), novel.sortDescending().takeIf { novel.sorting == mode }) {
            onChange(ChapterFlagChange.Sorting(mode))
        }
    }
}

@Composable
internal fun DisplayPage(novel: Novel, onChange: (ChapterFlagChange) -> Unit) {
    listOf(
        R.string.novel_chapter_display_title_label to Novel.CHAPTER_DISPLAY_NAME,
        R.string.novel_chapter_display_number_label to Novel.CHAPTER_DISPLAY_NUMBER,
    ).forEach { (label, mode) ->
        RadioItem(stringResource(label), novel.displayMode == mode) { onChange(ChapterFlagChange.DisplayMode(mode)) }
    }
}

private fun TriStateFilter.choice(): FilterChoice = when (this) {
    TriStateFilter.DISABLED -> FilterChoice.Any
    TriStateFilter.ENABLED_IS -> FilterChoice.Include
    TriStateFilter.ENABLED_NOT -> FilterChoice.Exclude
}

/** The flag of a filter whose [included] and [excluded] states the novel's flags spell so. */
private fun FilterChoice.flag(included: Long, excluded: Long): Long = when (this) {
    FilterChoice.Any -> 0L
    FilterChoice.Include -> included
    FilterChoice.Exclude -> excluded
}
