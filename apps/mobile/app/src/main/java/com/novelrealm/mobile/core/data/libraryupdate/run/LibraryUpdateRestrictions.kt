// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/data/library/LibraryUpdateWorker.kt.
// Modified for Novel Realm: the queue of addMangaToQueue as a pure function; a novel whose site list never completed
// is always updated, whatever the restrictions; the rule of the shelves is CategoryFilter's.
package com.novelrealm.mobile.core.data.libraryupdate.run

import com.novelrealm.mobile.core.data.category.CategoryFilter
import com.novelrealm.mobile.core.data.novel.LibraryNovel
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.novel.UpdateStrategy
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import kotlin.time.Instant

/**
 * What an update checks: the shelf the member asked for, else the shelves the settings keep, and the restrictions of
 * the settings with the end of today's release window.
 */
data class UpdateScope(
    val categoryId: Long? = null,
    val shelves: CategoryFilter = CategoryFilter(),
    val restrictions: Set<String> = emptySet(),
    val windowEnd: Instant? = null,
)

// Mihon checks the restrictions in this order, and logs the first that skips a novel.
private val REASONS = linkedMapOf(
    LibraryPreferences.NOVEL_NON_COMPLETED to "completed",
    LibraryPreferences.NOVEL_HAS_UNREAD to "not caught up",
    LibraryPreferences.NOVEL_NON_READ to "not started",
    LibraryPreferences.NOVEL_OUTSIDE_RELEASE_PERIOD to "not in release period",
)

/** Only rejections within the requested shelves count towards the feedback for a manual update. */
data class UpdateQueue(val novels: List<LibraryNovel>, val skipped: Int)

/** Mihon's queue of the library update: the novels of the scope the restrictions do not skip, by title. */
object LibraryUpdateRestrictions {

    fun queue(library: List<LibraryNovel>, scope: UpdateScope): UpdateQueue {
        val candidates = library.filter { it.inScope(scope) }
        val novels = candidates
            .filter { it.novel.chapterListCompleteAt == null || skipReason(it, scope) == null }
            .sortedBy { it.novel.title }

        return UpdateQueue(novels, candidates.size - novels.size)
    }

    /** Why the restrictions skip [item], as Mihon logs it; null when it is checked. */
    fun skipReason(item: LibraryNovel, scope: UpdateScope): String? {
        val novel = item.novel
        val end = scope.windowEnd
        val outsidePeriod = end != null && novel.nextUpdate.let { next -> next != null && next > end }

        return when {
            novel.updateStrategy == UpdateStrategy.ONLY_FETCH_ONCE && item.totalChapters > 0L -> "not always updated"
            else -> REASONS.entries
                .firstOrNull { (key, _) -> key in scope.restrictions && item.isSkippedBy(key, outsidePeriod) }?.value
        }
    }

    private fun LibraryNovel.isSkippedBy(restriction: String, outsidePeriod: Boolean): Boolean = when (restriction) {
        LibraryPreferences.NOVEL_NON_COMPLETED -> novel.status.toInt() == SNovel.Status.COMPLETED.ordinal
        LibraryPreferences.NOVEL_HAS_UNREAD -> unreadCount != 0L
        LibraryPreferences.NOVEL_NON_READ -> totalChapters > 0L && !hasStarted
        LibraryPreferences.NOVEL_OUTSIDE_RELEASE_PERIOD -> outsidePeriod
        else -> false
    }

    private fun LibraryNovel.inScope(scope: UpdateScope): Boolean {
        val asked = scope.categoryId

        return if (asked != null) asked in categories else scope.shelves.accepts(categories)
    }
}
