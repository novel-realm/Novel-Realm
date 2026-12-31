// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, data/src/main/java/tachiyomi/data/manga/MangaRepositoryImpl.kt (the library
// half: the library, the favorites, the duplicates, the upcoming novels and the clean-up of the novels left outside).
// Modified for Novel Realm: manga renamed novel; the queries run through the profile's DatabaseHandler; a duplicate
// counts the chapters the site still lists; the upcoming novels filtered by categories as the Updates tab is.
package com.novelrealm.mobile.core.data.novel

import app.cash.sqldelight.async.coroutines.awaitAsList
import com.novelrealm.mobile.core.data.category.CategoryFilter
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import com.novelrealm.mobile.core.database.Novel as NovelRow

private const val DELETE_BATCH_SIZE = 500

class LibraryRepository(private val handler: DatabaseHandler) {

    suspend fun getLibraryNovel(): List<LibraryNovel> = handler.await {
        libraryViewQueries.library().awaitAsList().map { it.toLibraryNovel() }
    }

    fun getLibraryNovelAsFlow(): Flow<List<LibraryNovel>> =
        handler.subscribeToList { libraryViewQueries.library() }.map { rows -> rows.map { it.toLibraryNovel() } }

    suspend fun getFavorites(): List<Novel> = handler.await {
        novelQueries.getFavorites(::NovelRow).awaitAsList().map { it.toNovel() }
    }

    fun getFavoritesBySourceId(sourceId: Long): Flow<List<Novel>> =
        handler.subscribeToList { novelQueries.getFavoriteBySourceId(sourceId, ::NovelRow) }
            .map { rows -> rows.map { it.toNovel() } }

    /** The sources holding library novels, with how many each holds. */
    suspend fun getSourceIdWithFavoriteCount(): Map<Long, Long> = handler.await {
        novelQueries.getSourceIdWithFavoriteCount().awaitAsList().associate { it.source_id to it.novel_count }
    }

    fun subscribeSourceIdWithFavoriteCount(): Flow<Map<Long, Long>> =
        handler.subscribeToList { novelQueries.getSourceIdWithFavoriteCount() }
            .map { rows -> rows.associate { it.source_id to it.novel_count } }

    suspend fun getDuplicateLibraryNovel(id: Long, title: String): List<DuplicateNovel> = handler.await {
        val novels = novelQueries.getDuplicateLibraryNovel(id, title, ::NovelRow).awaitAsList()
        val counts = chapterQueries.getChapterCounts(novels.map { it.id }).awaitAsList()
            .associate { it.novel_id to it.chapter_count }

        novels.map { DuplicateNovel(it.toNovel(), counts[it.id] ?: 0) }
    }

    suspend fun getUpcomingNovel(startOfDay: Instant, statuses: Set<Long>, filter: CategoryFilter): List<Novel> =
        handler.await {
            novelQueries.getUpcomingNovel(
                startOfDay = startOfDay,
                statuses = statuses,
                includedEmpty = filter.included.isEmpty(),
                includedCategories = filter.included,
                excludedEmpty = filter.excluded.isEmpty(),
                excludedCategories = filter.excluded,
                mapper = ::NovelRow,
            ).awaitAsList().map { it.toNovel() }
        }

    /** The novels the member read without adding them to the library, which the database clean-up may keep. */
    suspend fun getReadNovelNotInLibrary(): List<Novel> = handler.await {
        novelQueries.getReadNovelNotInLibrary().awaitAsList().map { it.toNovel() }
    }

    fun subscribeSourceIdWithNonLibraryCount(keepRead: Boolean): Flow<Map<Long, Long>> =
        handler.subscribeToList { novelQueries.deletableNovels(if (keepRead) 1 else 0) }
            .map { rows -> rows.groupingBy { it.source_id }.fold(0L) { count, _ -> count + 1 } }
            .flowOn(handler.io)

    /**
     * Deletes the novels outside the library from [sourceIds], those the member started reading kept if [keepRead],
     * and those with a change the sync has yet to push always kept.
     */
    suspend fun deleteNonLibraryNovel(sourceIds: List<Long>, keepRead: Boolean) = handler.write {
        val selected = sourceIds.toSet()
        val ids = database.novelQueries.deletableNovels(if (keepRead) 1 else 0).awaitAsList()
            .filter { it.source_id in selected }.map { it.id }

        ids.chunked(DELETE_BATCH_SIZE).forEach { database.novelQueries.deleteNonLibraryNovel(it) }

        ids.size
    }
}
