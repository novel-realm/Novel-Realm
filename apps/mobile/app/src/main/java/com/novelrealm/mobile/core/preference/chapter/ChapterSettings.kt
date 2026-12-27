// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Adapted from Mihon's Manga.kt, ChapterFilter.kt and SetMangaChapterFlags.kt at 6770b88.
package com.novelrealm.mobile.core.preference.chapter

import com.novelrealm.mobile.core.preference.checkbox.TriStateFilter

/** A change of one of the chapter list settings of a novel, as Mihon's chapter settings dialog makes them. */
sealed interface ChapterFlagChange {
    data class UnreadFilter(val flag: Long) : ChapterFlagChange
    data class BookmarkFilter(val flag: Long) : ChapterFlagChange
    data class DisplayMode(val flag: Long) : ChapterFlagChange
    data class DownloadedFilter(val flag: Long) : ChapterFlagChange

    /** A sort, ascending; the same sort again flips its direction. */
    data class Sorting(val flag: Long) : ChapterFlagChange

    /** Every filter off, in one write. */
    data object ClearFilters : ChapterFlagChange
}

internal fun Long.setFlag(flag: Long, mask: Long): Long = this and mask.inv() or (flag and mask)

/** One chapter list's options. A drawer can change its copy without writing to the novel. */
@JvmInline
value class ChapterSettings(val chapterFlags: Long) {
    val sorting: Long get() = chapterFlags and CHAPTER_SORTING_MASK

    val displayMode: Long get() = chapterFlags and CHAPTER_DISPLAY_MASK

    fun sortDescending(): Boolean = chapterFlags and CHAPTER_SORT_DIR_MASK == CHAPTER_SORT_DESC

    val unreadFilter: TriStateFilter
        get() = when (chapterFlags and CHAPTER_UNREAD_MASK) {
            CHAPTER_SHOW_UNREAD -> TriStateFilter.ENABLED_IS
            CHAPTER_SHOW_READ -> TriStateFilter.ENABLED_NOT
            else -> TriStateFilter.DISABLED
        }

    val bookmarkedFilter: TriStateFilter
        get() = when (chapterFlags and CHAPTER_BOOKMARKED_MASK) {
            CHAPTER_SHOW_BOOKMARKED -> TriStateFilter.ENABLED_IS
            CHAPTER_SHOW_NOT_BOOKMARKED -> TriStateFilter.ENABLED_NOT
            else -> TriStateFilter.DISABLED
        }

    fun downloadedFilter(downloadedOnly: Boolean): TriStateFilter = when {
        downloadedOnly -> TriStateFilter.ENABLED_IS
        chapterFlags and CHAPTER_DOWNLOADED_MASK == CHAPTER_SHOW_DOWNLOADED -> TriStateFilter.ENABLED_IS
        chapterFlags and CHAPTER_DOWNLOADED_MASK == CHAPTER_SHOW_NOT_DOWNLOADED -> TriStateFilter.ENABLED_NOT
        else -> TriStateFilter.DISABLED
    }

    fun chaptersFiltered(downloadedOnly: Boolean): Boolean = unreadFilter != TriStateFilter.DISABLED ||
        downloadedFilter(downloadedOnly) != TriStateFilter.DISABLED || bookmarkedFilter != TriStateFilter.DISABLED

    fun changed(change: ChapterFlagChange): Long = when (change) {
        is ChapterFlagChange.UnreadFilter -> chapterFlags.setFlag(change.flag, CHAPTER_UNREAD_MASK)
        is ChapterFlagChange.BookmarkFilter -> chapterFlags.setFlag(change.flag, CHAPTER_BOOKMARKED_MASK)
        is ChapterFlagChange.DownloadedFilter -> chapterFlags.setFlag(change.flag, CHAPTER_DOWNLOADED_MASK)
        is ChapterFlagChange.DisplayMode -> chapterFlags.setFlag(change.flag, CHAPTER_DISPLAY_MASK)
        is ChapterFlagChange.Sorting -> sorted(change.flag)
        ChapterFlagChange.ClearFilters -> chapterFlags and FILTER_MASK.inv()
    }

    private fun sorted(mode: Long): Long {
        val direction = if (sorting == mode && !sortDescending()) CHAPTER_SORT_DESC else CHAPTER_SORT_ASC

        return chapterFlags.setFlag(mode, CHAPTER_SORTING_MASK).setFlag(direction, CHAPTER_SORT_DIR_MASK)
    }

    companion object {
        const val CHAPTER_SORT_DESC = 0x00000000L
        const val CHAPTER_SORT_ASC = 0x00000001L
        const val CHAPTER_SORT_DIR_MASK = 0x00000001L

        const val CHAPTER_SHOW_UNREAD = 0x00000002L
        const val CHAPTER_SHOW_READ = 0x00000004L
        const val CHAPTER_UNREAD_MASK = 0x00000006L

        const val CHAPTER_SHOW_DOWNLOADED = 0x00000008L
        const val CHAPTER_SHOW_NOT_DOWNLOADED = 0x00000010L
        const val CHAPTER_DOWNLOADED_MASK = 0x00000018L

        const val CHAPTER_SHOW_BOOKMARKED = 0x00000020L
        const val CHAPTER_SHOW_NOT_BOOKMARKED = 0x00000040L
        const val CHAPTER_BOOKMARKED_MASK = 0x00000060L

        const val CHAPTER_SORTING_SOURCE = 0x00000000L
        const val CHAPTER_SORTING_NUMBER = 0x00000100L
        const val CHAPTER_SORTING_UPLOAD_DATE = 0x00000200L
        const val CHAPTER_SORTING_ALPHABET = 0x00000300L
        const val CHAPTER_SORTING_MASK = 0x00000300L

        const val CHAPTER_DISPLAY_NAME = 0x00000000L
        const val CHAPTER_DISPLAY_NUMBER = 0x00100000L
        const val CHAPTER_DISPLAY_MASK = 0x00100000L

        private const val FILTER_MASK = CHAPTER_UNREAD_MASK or CHAPTER_DOWNLOADED_MASK or CHAPTER_BOOKMARKED_MASK
    }
}
