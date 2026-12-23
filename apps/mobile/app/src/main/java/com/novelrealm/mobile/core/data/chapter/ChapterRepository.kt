// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, data/src/main/java/tachiyomi/data/chapter/ChapterRepositoryImpl.kt (the reads
// and the member's marks; the site list writes are ChapterListRepository).
// Modified for Novel Realm: manga renamed novel; no scanlator filter; the queries run through the profile's
// DatabaseHandler; update is the write funnel of the marks, which stamps each group set and marks the row for the sync;
// setRead marks many chapters in one statement, and an unread chapter's position goes back to its start in the same
// transaction; every finish waits for the server beside the last one, which the row of the chapter keeps, and the first
// one keeps the day the chapter was read before it.
package com.novelrealm.mobile.core.data.chapter

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class ChapterRepository(private val handler: DatabaseHandler) {

    /** The chapter [id] with how far it was read, which its row alone does not carry. */
    suspend fun getChapterById(id: Long): Chapter? = handler.await {
        val position = chapter_positionQueries.getPosition(id, positionOf).awaitAsOneOrNull()

        chapterQueries.getChapterById(id).awaitAsOneOrNull()?.toChapter(position ?: ChapterPosition.START)
    }

    /** The chapters the site still lists, [withRemoved] those it stopped listing too, with how far each was read. */
    suspend fun getChaptersByNovelId(novelId: Long, withRemoved: Boolean = false): List<Chapter> = handler.await {
        chapterQueries.getChaptersByNovelId(novelId, withRemoved).awaitAsList().map { it.toChapter() }
    }

    fun subscribeChaptersByNovelId(novelId: Long, withRemoved: Boolean = false): Flow<List<Chapter>> =
        handler.subscribeToList { chapterQueries.getChaptersByNovelId(novelId, withRemoved) }
            .map { rows -> rows.map { it.toChapter() } }

    /** A complete edition on this phone, independent of filters or the next sync of the reader's progress. */
    fun finishedEdition(serverNovelId: Long): Flow<Boolean> =
        handler.subscribeToOneOrNull { novel_linkQueries.finishedEdition(serverNovelId) }
            .map { it != null }
            .distinctUntilChanged()

    suspend fun getChaptersByNovelIds(novelIds: List<Long>): Map<Long, List<Chapter>> = handler.await {
        chapterQueries.getChaptersByNovelIds(novelIds).awaitAsList().map { it.toChapter() }.groupBy { it.novelId }
    }

    suspend fun getChapterSummaryByNovelId(novelId: Long): ChapterSummary = handler.await {
        chapterQueries.getChapterSummaryByNovelId(novelId, ::ChapterSummary).awaitAsOne()
    }

    suspend fun getBookmarkedChaptersByNovelId(novelId: Long): List<Chapter> = handler.await {
        chapterQueries.getBookmarkedChaptersByNovelId(novelId).awaitAsList().map { it.toChapter() }
    }

    suspend fun getChapterByUrlAndNovelId(url: String, novelId: Long): Chapter? = handler.await {
        chapterQueries.getChapterByUrlAndNovelId(novelId, url).awaitAsOneOrNull()?.toChapter()
    }

    suspend fun update(update: ChapterUpdate) = updateAll(listOf(update))

    suspend fun updateAll(updates: List<ChapterUpdate>) = handler.write {
        updates.forEach { update ->
            // Before the update, which moves the read mark and the finish it goes by.
            if (update.finishedAt != null) database.chapter_finishQueries.keepFirstReading(update.id)

            database.chapterQueries.update(
                readSet = update.isSet(update::read),
                userRead = update.read == true,
                stamp = stamp,
                bookmarkSet = update.isSet(update::bookmark),
                userBookmark = update.bookmark == true,
                finishedSet = update.isSet(update::finishedAt),
                userFinishedAt = update.finishedAt,
                stateDateFetch = update.dateFetch,
                memberSet = update.setsMemberState,
                id = update.id,
            )

            update.finishedAt?.let {
                database.chapter_finishQueries.insert(finishedAt = it.toEpochMilliseconds(), chapterId = update.id)
            }
        }
    }

    /**
     * Marks [chapterIds] read or unread in one statement, one stamp for all of them; unread ones start again from their
     * beginning, in the same transaction.
     */
    suspend fun setRead(chapterIds: List<Long>, read: Boolean) {
        if (chapterIds.isEmpty()) return

        handler.write {
            database.chapterQueries.setRead(read, stamp, chapterIds)

            if (!read) database.chapter_positionQueries.resetPositions(stamp, chapterIds)
        }
    }
}
