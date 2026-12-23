// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, domain/src/main/java/tachiyomi/domain/updates/model/UpdatesWithRelations.kt
// and the mapping of data/src/main/java/tachiyomi/data/updates/UpdatesRepositoryImpl.kt.
// Modified for Novel Realm: manga renamed novel; the page read replaced by the position and the number of blocks; the
// filters of the tab gathered in one class.
package com.novelrealm.mobile.core.data.updates

import com.novelrealm.mobile.core.data.category.CategoryFilter
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.novel.NovelCover
import kotlin.time.Instant

data class UpdatesWithRelations(
    val novelId: Long,
    val novelTitle: String,
    val chapterId: Long,
    val chapterName: String,
    /** The number the phone recognized, -1 when it read none. */
    val chapterNumber: Double,
    val scanlator: String?,
    val chapterUrl: String,
    val read: Boolean,
    val bookmark: Boolean,
    val position: ChapterPosition,
    val blockCount: Long?,
    val sourceId: Long,
    val dateFetch: Instant,
    val coverData: NovelCover,
)

/** The filters of the Updates tab: each null keeps both kinds of chapters. */
data class UpdatesFilter(
    val read: Boolean? = null,
    val started: Boolean? = null,
    val bookmarked: Boolean? = null,
    val categories: CategoryFilter = CategoryFilter(),
)

/** The columns of a query of updatesView, in its order, then the number of the chapter, which the view leaves out. */
internal data class UpdatesRow(
    val novelId: Long,
    val novelTitle: String,
    val chapterId: Long,
    val chapterName: String,
    val scanlator: String?,
    val chapterUrl: String,
    val read: Boolean,
    val bookmark: Boolean,
    val block: Long,
    val blockOffset: Long,
    val blockCount: Long?,
    val sourceId: Long,
    val favorite: Boolean,
    val thumbnailUrl: String?,
    val coverLastModified: Instant?,
    val customCover: String?,
    val dateUpload: Instant?,
    val dateFetch: Instant,
    val chapterNumber: Double,
)

internal fun UpdatesRow.toUpdatesWithRelations(): UpdatesWithRelations = UpdatesWithRelations(
    novelId = novelId,
    novelTitle = novelTitle,
    chapterId = chapterId,
    chapterName = chapterName,
    chapterNumber = chapterNumber,
    scanlator = scanlator,
    chapterUrl = chapterUrl,
    read = read,
    bookmark = bookmark,
    position = ChapterPosition(block, blockOffset),
    blockCount = blockCount,
    sourceId = sourceId,
    dateFetch = dateFetch,
    coverData = NovelCover(novelId, sourceId, favorite, thumbnailUrl, coverLastModified, customCover),
)
