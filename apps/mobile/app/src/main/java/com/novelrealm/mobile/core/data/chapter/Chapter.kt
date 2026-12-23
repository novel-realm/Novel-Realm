// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, domain/src/main/java/tachiyomi/domain/chapter/model/Chapter.kt,
// ChapterUpdate.kt and the mapping of data/src/main/java/tachiyomi/data/chapter/ChapterRepositoryImpl.kt.
// Modified for Novel Realm: manga renamed novel; the page read replaced by the paragraph and its share, read from
// chapter_position; the reader's finish, the number of blocks, the time the site stopped listing the chapter and the
// provisional flag; no version or last modification, which the sync stamps per group instead.
package com.novelrealm.mobile.core.data.chapter

import com.novelrealm.mobile.core.database.GetChaptersByNovelId
import com.novelrealm.mobile.core.database.write.PartialUpdate
import kotlin.time.Instant
import kotlinx.serialization.json.JsonObject
import com.novelrealm.mobile.core.database.Chapter as ChapterRow

/**
 * How far a chapter was read: the paragraph at the top of the reader and the share of it scrolled past, in parts of
 * [OFFSET_SCALE].
 */
data class ChapterPosition(val block: Long, val blockOffset: Long) {

    /**
     * The share of a chapter of [blockCount] paragraphs read down to here, in percent, as every list shows it while
     * the chapter is begun and not [read]; null otherwise, or before its text was opened and counted.
     */
    fun percentRead(blockCount: Long?, read: Boolean): Int? {
        val blocks = blockCount?.takeIf { it > 0 && !read && this != START } ?: return null
        val share = (block + blockOffset.toDouble() / OFFSET_SCALE) / blocks

        return (share * FULL_PERCENT).toInt().coerceIn(1, FULL_PERCENT - 1)
    }

    companion object {
        const val OFFSET_SCALE = 10_000L
        val START = ChapterPosition(0, 0)

        private const val FULL_PERCENT = 100
    }
}

/** The stamps of a chapter's read and bookmark marks: 0 for a mark the member never set. */
data class MarkStamps(val read: Long, val bookmark: Long)

data class ChapterSummary(val chapterCount: Long, val latestChapterNumber: Double?)

data class Chapter(
    val id: Long,
    val novelId: Long,
    val url: String,
    val name: String,
    val scanlator: String?,
    val chapterNumber: Double,
    val dateUpload: Instant?,
    val sourceOrder: Long,
    val memo: JsonObject,
    val read: Boolean,
    val bookmark: Boolean,
    val finishedAt: Instant?,
    val dateFetch: Instant,
    val blockCount: Long?,
    val removedAt: Instant?,
    val provisional: Boolean,
    val position: ChapterPosition,
) {
    val isRecognizedNumber: Boolean get() = chapterNumber >= 0f

    fun copyFrom(other: Chapter): Chapter = copy(
        name = other.name,
        url = other.url,
        dateUpload = other.dateUpload,
        chapterNumber = other.chapterNumber,
        scanlator = other.scanlator?.ifBlank { null },
        memo = other.memo,
    )
}

/** A change of the member's marks on a chapter, each one stamped and sent to the sync, or of its fetch date. */
class ChapterUpdate(val id: Long, block: ChapterUpdate.() -> Unit) : PartialUpdate() {
    var read: Boolean? by field(null)
    var bookmark: Boolean? by field(null)
    var finishedAt: Instant? by field(null)
    var dateFetch: Instant? by field(null)

    init {
        block()
    }

    internal val setsMemberState: Boolean
        get() = isSet(::read) || isSet(::bookmark) || isSet(::finishedAt)
}

internal fun ChapterRow.toChapter(position: ChapterPosition = ChapterPosition.START): Chapter = Chapter(
    id = id,
    novelId = novel_id,
    url = remote_url,
    name = remote_name,
    scanlator = remote_scanlator,
    chapterNumber = remote_chapter_number,
    dateUpload = remote_date_upload,
    sourceOrder = remote_order,
    memo = remote_memo,
    read = user_read,
    bookmark = user_bookmark,
    finishedAt = user_finished_at,
    dateFetch = state_date_fetch,
    blockCount = state_block_count,
    removedAt = state_removed_at,
    provisional = state_provisional,
    position = position,
)

internal fun GetChaptersByNovelId.toChapter(): Chapter = Chapter(
    id = id,
    novelId = novel_id,
    url = remote_url,
    name = remote_name,
    scanlator = remote_scanlator,
    chapterNumber = remote_chapter_number,
    dateUpload = remote_date_upload,
    sourceOrder = remote_order,
    memo = remote_memo,
    read = user_read,
    bookmark = user_bookmark,
    finishedAt = user_finished_at,
    dateFetch = state_date_fetch,
    blockCount = state_block_count,
    removedAt = state_removed_at,
    provisional = state_provisional,
    position = ChapterPosition(block, block_offset),
)
