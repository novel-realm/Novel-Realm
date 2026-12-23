// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/domain/chapter/model/ChapterFilter.kt,
// domain/src/main/java/tachiyomi/domain/chapter/service/ChapterSort.kt, the filters of
// domain/src/main/java/tachiyomi/domain/manga/model/Manga.kt and
// app/src/main/java/eu/kanade/domain/manga/model/Manga.kt,
// app/src/main/java/eu/kanade/tachiyomi/util/chapter/ChapterGetNextUnread.kt (nextUnread),
// and core/common/src/main/kotlin/tachiyomi/core/common/util/lang/SortUtil.kt.
// Modified for Novel Realm: manga renamed novel; no local source; whether a chapter is downloaded is asked of the
// caller, which holds the download cache; the filter states are TriStateFilter.
package com.novelrealm.mobile.core.data.chapterlookup

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.preference.checkbox.TriStateFilter
import java.text.Collator
import java.util.Locale

private val collator by lazy { Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY } }

val Novel.unreadFilter: TriStateFilter
    get() = when (chapterFlags and Novel.CHAPTER_UNREAD_MASK) {
        Novel.CHAPTER_SHOW_UNREAD -> TriStateFilter.ENABLED_IS
        Novel.CHAPTER_SHOW_READ -> TriStateFilter.ENABLED_NOT
        else -> TriStateFilter.DISABLED
    }

val Novel.bookmarkedFilter: TriStateFilter
    get() = when (chapterFlags and Novel.CHAPTER_BOOKMARKED_MASK) {
        Novel.CHAPTER_SHOW_BOOKMARKED -> TriStateFilter.ENABLED_IS
        Novel.CHAPTER_SHOW_NOT_BOOKMARKED -> TriStateFilter.ENABLED_NOT
        else -> TriStateFilter.DISABLED
    }

fun Novel.downloadedFilter(downloadedOnly: Boolean): TriStateFilter = when {
    downloadedOnly -> TriStateFilter.ENABLED_IS
    chapterFlags and Novel.CHAPTER_DOWNLOADED_MASK == Novel.CHAPTER_SHOW_DOWNLOADED -> TriStateFilter.ENABLED_IS
    chapterFlags and Novel.CHAPTER_DOWNLOADED_MASK == Novel.CHAPTER_SHOW_NOT_DOWNLOADED -> TriStateFilter.ENABLED_NOT
    else -> TriStateFilter.DISABLED
}

fun Novel.chaptersFiltered(downloadedOnly: Boolean): Boolean = unreadFilter != TriStateFilter.DISABLED ||
    downloadedFilter(downloadedOnly) != TriStateFilter.DISABLED || bookmarkedFilter != TriStateFilter.DISABLED

inline fun applyFilter(filter: TriStateFilter, predicate: () -> Boolean): Boolean = when (filter) {
    TriStateFilter.DISABLED -> true
    TriStateFilter.ENABLED_IS -> predicate()
    TriStateFilter.ENABLED_NOT -> !predicate()
}

/** The chapters the novel's filters keep, in its order; [isDownloaded] tells whether one is downloaded. */
fun List<Chapter>.applyFilters(novel: Novel, downloadedOnly: Boolean,
    isDownloaded: (Chapter) -> Boolean): List<Chapter> {
    val unread = novel.unreadFilter
    val downloaded = novel.downloadedFilter(downloadedOnly)
    val bookmarked = novel.bookmarkedFilter

    return filter { applyFilter(unread) { !it.read } }
        .filter { applyFilter(bookmarked) { it.bookmark } }
        .filter { applyFilter(downloaded) { isDownloaded(it) } }
        .sortedWith(getChapterSort(novel))
}

/**
 * The chapter to resume [novel] with, among those its page lists, filtered and in its order: the first unread one in
 * reading order. The page and the cover of the library both open it.
 */
fun List<Chapter>.nextUnread(novel: Novel): Chapter? =
    if (novel.sortDescending()) lastOrNull { !it.read } else firstOrNull { !it.read }

/** The order of the novel's chapter list: by the site's order, number, upload date or name. */
fun getChapterSort(novel: Novel, sortDescending: Boolean = novel.sortDescending()): Comparator<Chapter> {
    val ascending: Comparator<Chapter> = when (novel.sorting) {
        Novel.CHAPTER_SORTING_NUMBER -> compareBy { it.chapterNumber }
        Novel.CHAPTER_SORTING_UPLOAD_DATE -> compareBy { it.dateUpload }
        Novel.CHAPTER_SORTING_ALPHABET -> Comparator { first, second -> collator.compare(first.name, second.name) }
        // The site lists the newest first: its order read backwards is the oldest first. A chapter the site removed
        // holds the place of the one it came after
        else -> compareByDescending<Chapter> { it.sourceOrder }.thenBy { it.removedAt != null }
            .thenBy { it.chapterNumber }
    }

    return if (sortDescending) ascending.reversed() else ascending
}
