// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, domain/src/main/java/tachiyomi/domain/history/interactor/GetNextChapters.kt.
// Modified for Novel Realm: manga renamed novel; no scanlator filter; a chapter the site stopped listing, which Mihon
// deletes with its history, resumes at itself or at the chapter that took its place.
package com.novelrealm.mobile.core.data.history

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapterlookup.GetChapter
import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.chapterlookup.getChapterSort
import com.novelrealm.mobile.core.data.novellookup.GetNovel

class GetNextChapters(
    private val getChaptersByNovelId: GetChaptersByNovelId,
    private val getNovel: GetNovel,
    private val historyRepository: HistoryRepository,
    private val getChapter: GetChapter,
) {

    suspend fun await(onlyUnread: Boolean = true): List<Chapter> {
        val history = historyRepository.getLastHistory() ?: return emptyList()

        return await(history.novelId, history.chapterId, onlyUnread)
    }

    suspend fun await(novelId: Long, onlyUnread: Boolean = true): List<Chapter> {
        val novel = getNovel.await(novelId) ?: return emptyList()
        val chapters = getChaptersByNovelId.await(novelId).sortedWith(getChapterSort(novel, sortDescending = false))

        return if (onlyUnread) chapters.filterNot { it.read } else chapters
    }

    suspend fun await(novelId: Long, fromChapterId: Long, onlyUnread: Boolean = true): List<Chapter> {
        val chapters = await(novelId, onlyUnread)
        val currentIndex = chapters.indexOfFirst { it.id == fromChapterId }
        val nextChapters = chapters.subList(maxOf(0, currentIndex), chapters.size)

        // The next chapter is the current one while it is not read through, and the one after it once it is
        return when {
            onlyUnread -> nextChapters
            currentIndex < 0 -> getChapter.await(fromChapterId)?.let { fromUnlisted(it, chapters) }.orEmpty()
            nextChapters.first().read -> nextChapters.drop(1)
            else -> nextChapters
        }
    }

    // The chapter the site moved to another address took the number and the fetch date of the old one. The number alone
    // may be that of another volume, where the numbers start again.
    private fun fromUnlisted(unlisted: Chapter, chapters: List<Chapter>): List<Chapter> {
        val moved = chapters.dropWhile {
            it.chapterNumber != unlisted.chapterNumber || it.dateFetch != unlisted.dateFetch
        }

        val following = chapters.dropWhile { !it.isPublishedAfter(unlisted) }

        return when {
            moved.isNotEmpty() -> if (unlisted.read || moved.first().read) moved.drop(1) else moved
            unlisted.read -> following
            else -> listOf(unlisted) + following
        }
    }
}

/** Whether this chapter comes after [other]: by their upload dates, then by their numbers without them. */
private fun Chapter.isPublishedAfter(other: Chapter): Boolean {
    val date = dateUpload
    val otherDate = other.dateUpload

    return if (date == null || otherDate == null || date == otherDate) {
        chapterNumber > other.chapterNumber
    } else {
        date > otherDate
    }
}
