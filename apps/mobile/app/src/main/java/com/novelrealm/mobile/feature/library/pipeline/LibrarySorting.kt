// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/library/LibraryViewModel.kt
// (applyGrouping and applySort) and domain/src/main/java/tachiyomi/domain/library/model/LibrarySortMode.kt
// (Category.sort).
// Modified for Novel Realm: manga renamed novel; no tracker score; the comparator of each type a function of its own,
// and the random seed given rather than read from the preferences; a category takes the library's sort when the
// categories share the display settings, so that a new library reads from A to Z.
package com.novelrealm.mobile.feature.library.pipeline

import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.preference.library.LibrarySort
import com.novelrealm.mobile.core.preference.library.titleCollator
import kotlin.random.Random

val Category?.sort: LibrarySort
    get() = LibrarySort.valueOf(this?.flags)

/** [this] category ordered by [sort], its other flags kept. */
fun Category.sortedAs(sort: LibrarySort): Category = copy(flags = flags and sort.mask.inv() or sort.flag)

/** The ids of [this] novels in each category shown, the default one only when one of the novels is in it. */
fun List<LibraryItem>.applyGrouping(categories: List<Category>, showSystemCategory: Boolean):
    Map<Category, List<Long>> {
    val groupCache = mutableMapOf<Long, MutableList<Long>>()

    forEach { item ->
        item.libraryNovel.categories.forEach { categoryId ->
            groupCache.getOrPut(categoryId) { mutableListOf() }.add(item.id)
        }
    }

    return categories.filter { showSystemCategory || !it.isSystemCategory }
        .associateWith { groupCache[it.id]?.toList().orEmpty() }
}

/**
 * Each category in its own order, the title breaking the ties; a random order is the same for one [randomSeed], so
 * that the library does not reshuffle at each change of a novel.
 */
fun Map<Category, List<Long>>.applySort(favoritesById: Map<Long, LibraryItem>, randomSeed: Int):
    Map<Category, List<Long>> = mapValues { (category, ids) -> sorted(category.sort, ids, favoritesById, randomSeed) }

private fun sorted(sort: LibrarySort, ids: List<Long>, favoritesById: Map<Long, LibraryItem>, randomSeed: Int):
    List<Long> {
    if (sort.type == LibrarySort.Type.Random) return ids.shuffled(Random(randomSeed))

    val comparator = sort.comparator().let { if (sort.isAscending) it else it.reversed() }
        .thenComparator(sortAlphabetically)

    return ids.mapNotNull { favoritesById[it] }.sortedWith(comparator).map { it.id }
}

private val collator = titleCollator()

private val sortAlphabetically: (LibraryItem, LibraryItem) -> Int = { first, second ->
    collator.compare(first.libraryNovel.novel.title, second.libraryNovel.novel.title)
}

private fun LibrarySort.comparator(): Comparator<LibraryItem> = when (type) {
    LibrarySort.Type.Alphabetical -> Comparator(sortAlphabetically)
    LibrarySort.Type.LastRead -> compareBy(nullsFirst()) { it.libraryNovel.lastRead }
    LibrarySort.Type.LastUpdate -> compareBy(nullsFirst()) { it.libraryNovel.novel.lastUpdate }
    LibrarySort.Type.UnreadCount -> unreadFirst(isAscending)
    LibrarySort.Type.TotalChapters -> compareBy { it.libraryNovel.totalChapters }
    LibrarySort.Type.LatestChapter -> compareBy(nullsFirst()) { it.libraryNovel.latestUpload }
    LibrarySort.Type.ChapterFetchDate -> compareBy(nullsFirst()) { it.libraryNovel.chapterFetchedAt }
    LibrarySort.Type.DateAdded -> compareBy(nullsFirst()) { it.libraryNovel.novel.favoriteAt }
    LibrarySort.Type.Random -> error("A random order is shuffled, never compared")
}

/** Mihon's unread order: the novels with unread chapters first, whichever the direction. */
private fun unreadFirst(ascending: Boolean): Comparator<LibraryItem> = Comparator { first, second ->
    val firstUnread = first.libraryNovel.unreadCount
    val secondUnread = second.libraryNovel.unreadCount

    when {
        firstUnread == secondUnread -> 0
        firstUnread == 0L -> if (ascending) 1 else -1
        secondUnread == 0L -> if (ascending) -1 else 1
        else -> firstUnread.compareTo(secondUnread)
    }
}
