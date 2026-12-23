// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/domain/manga/model/Manga.kt (toSManga),
// domain/src/main/java/tachiyomi/domain/manga/model/Manga.kt (toDomainManga) and
// app/src/main/java/eu/kanade/domain/chapter/model/Chapter.kt (toSChapter, copyFromSChapter).
// Modified for Novel Realm: manga renamed novel; the status is the ordinal of SNovel.Status, which Mihon's status
// numbers follow; the scanlators of a chapter joined for display; an upload date of 0 stored as none.
package com.novelrealm.mobile.core.data.novellookup

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import kotlin.time.Instant

private val NO_TIME = Instant.fromEpochMilliseconds(0)

/** A novel as [sourceId] lists it, not stored yet: the row [NetworkToLocalNovel] inserts or finds. */
fun SNovel.toDomainNovel(sourceId: Long): Novel = Novel(
    id = -1,
    source = sourceId,
    url = url,
    title = title,
    author = author,
    artist = artist,
    description = description,
    genre = genres.ifEmpty { null },
    altTitles = altTitles.ifEmpty { null },
    status = status.ordinal.toLong(),
    thumbnailUrl = thumbnailUrl,
    updateStrategy = updateStrategy,
    memo = memo,
    favoriteAt = null,
    notes = "",
    chapterFlags = 0,
    movedTo = null,
    customCover = null,
    lastUpdate = null,
    nextUpdate = null,
    fetchInterval = 0,
    chapterListCompleteAt = null,
    coverLastModified = null,
    initialized = initialized,
    lastOpenedAt = null,
    variant = null,
)

fun Novel.toSNovel(): SNovel = SNovel(
    url = url,
    title = title,
    thumbnailUrl = thumbnailUrl,
    artist = artist,
    author = author,
    status = SNovel.Status.entries.getOrElse(status.toInt()) { SNovel.Status.UNKNOWN },
    description = description,
    genres = genre.orEmpty(),
    altTitles = altTitles.orEmpty(),
    updateStrategy = updateStrategy,
    memo = memo,
    initialized = initialized,
)

/** A chapter of [novelId] as its site lists it, the [sourceOrder]-th of the list, not stored yet. */
fun SChapter.toChapter(novelId: Long, sourceOrder: Long): Chapter = Chapter(
    id = -1,
    novelId = novelId,
    url = url,
    name = name,
    scanlator = scanlators.joinToString(", ").trim().ifBlank { null },
    chapterNumber = chapterNumber.toDouble(),
    dateUpload = dateUpload.takeIf { it > 0 }?.let(Instant::fromEpochMilliseconds),
    sourceOrder = sourceOrder,
    memo = memo,
    read = false,
    bookmark = false,
    finishedAt = null,
    dateFetch = NO_TIME,
    blockCount = null,
    removedAt = null,
    provisional = false,
    position = ChapterPosition.START,
)

fun Chapter.toSChapter(): SChapter = SChapter(
    url = url,
    name = name,
    chapterNumber = chapterNumber.toFloat(),
    scanlators = scanlator?.split(", ").orEmpty(),
    dateUpload = dateUpload?.toEpochMilliseconds() ?: 0,
    memo = memo,
)
