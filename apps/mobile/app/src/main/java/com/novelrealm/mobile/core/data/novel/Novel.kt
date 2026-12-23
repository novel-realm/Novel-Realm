// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, domain/src/main/java/tachiyomi/domain/manga/model/Manga.kt and the mapping of
// data/src/main/java/tachiyomi/data/manga/MangaMapper.kt.
// Modified for Novel Realm: manga renamed novel; no reader flags; the alternative titles, the migration record, the
// hash of a custom cover, the times the site list last completed and the novel screen last closed, and the language
// variant that listed the novel; no Java serialization, since no screen passes a novel in a bundle.
package com.novelrealm.mobile.core.data.novel

import com.novelrealm.mobile.core.data.source.novel.UpdateStrategy
import com.novelrealm.mobile.core.database.LibraryView
import kotlin.time.Instant
import kotlinx.serialization.json.JsonObject
import com.novelrealm.mobile.core.database.Novel as NovelRow

/** Where a migration moved a novel: the family key of the target's site and its address there. */
data class NovelMove(val source: String, val url: String)

/**
 * A novel the member has seen, from any entry point; in the library when [favoriteAt] is set. Its [source] is that of
 * its site's family, and [variant] the language variant of it that listed the novel, null when the source itself did.
 */
data class Novel(
    val id: Long,
    val source: Long,
    val url: String,
    val title: String,
    val author: String?,
    val artist: String?,
    val description: String?,
    val genre: List<String>?,
    val altTitles: List<String>?,
    val status: Long,
    val thumbnailUrl: String?,
    val updateStrategy: UpdateStrategy,
    val memo: JsonObject,
    val favoriteAt: Instant?,
    val notes: String,
    val chapterFlags: Long,
    val movedTo: NovelMove?,
    val customCover: String?,
    val lastUpdate: Instant?,
    val nextUpdate: Instant?,
    val fetchInterval: Int,
    val chapterListCompleteAt: Instant?,
    val coverLastModified: Instant?,
    val initialized: Boolean,
    val lastOpenedAt: Instant?,
    val variant: Long?,
) {
    val favorite: Boolean get() = favoriteAt != null

    /** The source whose language the novel is in. */
    val listedBy: Long get() = variant ?: source

    val sorting: Long get() = chapterFlags and CHAPTER_SORTING_MASK

    val displayMode: Long get() = chapterFlags and CHAPTER_DISPLAY_MASK

    fun sortDescending(): Boolean = chapterFlags and CHAPTER_SORT_DIR_MASK == CHAPTER_SORT_DESC

    companion object {
        const val SHOW_ALL = 0x00000000L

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
    }
}

/** A novel of the library whose title resembles another's, with its number of chapters. */
data class DuplicateNovel(val novel: Novel, val chapterCount: Long)

internal fun NovelRow.toNovel(): Novel = Novel(
    id = id,
    source = source_id,
    url = remote_url,
    title = remote_title,
    author = remote_author,
    artist = remote_artist,
    description = remote_description,
    genre = remote_genre,
    altTitles = remote_alt_titles,
    status = remote_status,
    thumbnailUrl = remote_cover,
    updateStrategy = remote_update_strategy,
    memo = remote_memo,
    favoriteAt = user_favorite_at,
    notes = user_notes,
    chapterFlags = user_chapter_flags,
    movedTo = movedTo(user_moved_to_source, user_moved_to_url),
    customCover = user_cover,
    lastUpdate = state_chapter_last_update,
    nextUpdate = state_chapter_next_update,
    fetchInterval = state_chapter_fetch_interval.toInt(),
    chapterListCompleteAt = state_chapter_list_complete_at,
    coverLastModified = state_cover_last_modified,
    initialized = state_initialized,
    lastOpenedAt = state_last_opened_at,
    variant = remote_variant_id,
)

internal fun LibraryView.toNovel(): Novel = Novel(
    id = id,
    source = source_id,
    url = remote_url,
    title = remote_title,
    author = remote_author,
    artist = remote_artist,
    description = remote_description,
    genre = remote_genre,
    altTitles = remote_alt_titles,
    status = remote_status,
    thumbnailUrl = remote_cover,
    updateStrategy = remote_update_strategy,
    memo = remote_memo,
    favoriteAt = user_favorite_at,
    notes = user_notes,
    chapterFlags = user_chapter_flags,
    movedTo = movedTo(user_moved_to_source, user_moved_to_url),
    customCover = user_cover,
    lastUpdate = state_chapter_last_update,
    nextUpdate = state_chapter_next_update,
    fetchInterval = state_chapter_fetch_interval.toInt(),
    chapterListCompleteAt = state_chapter_list_complete_at,
    coverLastModified = state_cover_last_modified,
    initialized = state_initialized,
    lastOpenedAt = state_last_opened_at,
    variant = remote_variant_id,
)

private fun movedTo(source: String?, url: String?): NovelMove? =
    if (source != null && url != null) NovelMove(source, url) else null
