// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, domain/src/main/java/tachiyomi/domain/chapter/service/MissingChapters.kt and
// the chapter list of the state of app/src/main/java/eu/kanade/tachiyomi/ui/manga/MangaViewModel.kt.
// Modified for Novel Realm: a list built once per change of the rows or of their downloads, off the main thread.
package com.novelrealm.mobile.feature.novel.chapters

import androidx.compose.runtime.Immutable
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.chapterlookup.applyFilters
import com.novelrealm.mobile.core.data.chapterlookup.chaptersFiltered
import com.novelrealm.mobile.core.data.chapterlookup.nextUnread
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.novel.Novel
import kotlin.math.floor

/** One line of the chapter list: a chapter, or Mihon's count of the chapters missing between two. */
@Immutable
sealed interface ChapterListItem {
    val key: String

    /** A chapter, and where it stands in the downloads; null when it is neither queued nor downloaded. */
    data class Item(val chapter: Chapter, val downloadState: Download.State? = null) : ChapterListItem {
        override val key: String get() = "chapter-${chapter.id}"
    }

    data class MissingCount(override val key: String, val count: Int) : ChapterListItem
}

/**
 * A novel's chapter list as its screen shows it: the [chapters] its filters keep in its order, the [items] drawn with
 * the gaps between them, the [total] of its chapters, how many its numbers miss, whether a filter hides some, and
 * Mihon's [next] chapter to read, never one the site removed and null while it is not known, [started] once one was
 * read.
 */
@Immutable
data class NovelChapterList(
    val chapters: List<Chapter>,
    val items: List<ChapterListItem>,
    val total: Int,
    val missingCount: Int,
    val filtered: Boolean,
    val next: Chapter? = null,
    val started: Boolean = false,
    /** Where the chapters queued or downloaded stand, by chapter id. */
    val downloadStates: Map<Long, Download.State> = emptyMap(),
    /** Mihon's downloaded-only mode, which keeps the downloaded filter on. */
    val downloadedOnly: Boolean = false,
) {
    companion object {
        val EMPTY = NovelChapterList(emptyList(), emptyList(), 0, 0, false)
    }
}

/** The downloads of a chapter list: Mihon's downloaded-only mode, and the state of each chapter queued or kept. */
internal data class ChapterDownloadView(val downloadedOnly: Boolean = false,
    val states: Map<Long, Download.State> = emptyMap())

/**
 * The list of [novel]'s [rows], filtered and sorted by its settings and its [downloads], the gaps told unless
 * [hideMissing].
 */
internal fun chapterListOf(novel: Novel, rows: List<Chapter>, hideMissing: Boolean,
    downloads: ChapterDownloadView = ChapterDownloadView()): NovelChapterList {
    val states = downloads.states
    val chapters = rows.applyFilters(novel, downloads.downloadedOnly) { states[it.id] == Download.State.DOWNLOADED }
    val items = if (hideMissing) {
        chapters.map { ChapterListItem.Item(it, states[it.id]) }
    } else {
        chapters.withGaps(novel.sortDescending(), states)
    }

    val missing = if (hideMissing) 0 else rows.map { it.chapterNumber }.missingChaptersCount()

    val next = chapters.filter { it.removedAt == null }.nextUnread(novel)

    return NovelChapterList(chapters, items, rows.size, missing, novel.chaptersFiltered(downloads.downloadedOnly),
        next, rows.any { it.read || it.position != ChapterPosition.START }, states, downloads.downloadedOnly)
}

/** Mihon's separators: between two chapters whose numbers skip some, the count of those skipped. */
private fun List<Chapter>.withGaps(descending: Boolean, states: Map<Long, Download.State>): List<ChapterListItem> {
    val items = ArrayList<ChapterListItem>(size + 1)

    forEachIndexed { index, chapter ->
        val before = getOrNull(index - 1)
        val (lower, higher) = if (descending) chapter to before else before to chapter

        if (higher != null) gapBetween(higher, lower)?.let(items::add)

        items += ChapterListItem.Item(chapter, states[chapter.id])
    }

    lastOrNull()?.takeIf { descending }?.let { gapBetween(it, null) }?.let(items::add)

    return items
}

/** The separator above [higher] down to [lower], or down to chapter 1 when [higher] is the oldest. */
private fun gapBetween(higher: Chapter, lower: Chapter?): ChapterListItem.MissingCount? {
    val count = if (lower == null) {
        (floor(higher.chapterNumber).toInt() - 1).coerceAtLeast(0)
    } else {
        calculateChapterGap(higher, lower)
    }

    return count.takeIf { it > 0 }?.let { ChapterListItem.MissingCount("${lower?.id}-${higher.id}", it) }
}

internal fun List<Double>.missingChaptersCount(): Int {
    // Unknown numbers are left out, and 16.5 counts as 16, which cannot tell it missing
    val chapters = filterNot { it == -1.0 }.map(Double::toInt).distinct().sorted()
    var missing = 0
    var previous = 0

    chapters.forEach { current ->
        if (current > previous + 1) missing += current - previous - 1

        previous = current
    }

    return missing
}

internal fun calculateChapterGap(higher: Chapter?, lower: Chapter?): Int {
    if (higher == null || lower == null) return 0

    return calculateChapterGap(higher.chapterNumber, lower.chapterNumber)
}

internal fun calculateChapterGap(higherNumber: Double, lowerNumber: Double): Int {
    if (higherNumber < 0.0 || lowerNumber < 0.0) return 0

    return floor(higherNumber).toInt() - floor(lowerNumber).toInt() - 1
}
