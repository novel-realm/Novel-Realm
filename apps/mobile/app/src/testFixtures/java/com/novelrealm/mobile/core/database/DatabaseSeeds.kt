package com.novelrealm.mobile.core.database

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterListChange
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.source.novel.UpdateStrategy
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.serialization.json.JsonObject

/** The time every seeded chapter was fetched at, unless a test names another. */
val SEED_TIME: Instant = Instant.fromEpochMilliseconds(1_700_000_000_000)

/** The time a seeded novel joined the library: before its chapters were fetched, so that they count as updates. */
val FAVORITE_TIME: Instant = SEED_TIME - 1.hours

/** A novel as a site lists it, not stored yet. */
fun networkNovel(title: String = "A River", sourceId: Long = 1, url: String = "/novel/${title.lowercase()}") = Novel(
    id = -1,
    source = sourceId,
    url = url,
    title = title,
    author = null,
    artist = null,
    description = null,
    genre = null,
    altTitles = null,
    status = 0,
    thumbnailUrl = null,
    updateStrategy = UpdateStrategy.ALWAYS_UPDATE,
    memo = JsonObject(emptyMap()),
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
    initialized = false,
    lastOpenedAt = null,
    variant = null,
)

/** A chapter as a site lists it, the [index]-th of the novel, not stored yet. */
fun networkChapter(novelId: Long, index: Int, fetchedAt: Instant = SEED_TIME) = Chapter(
    id = -1,
    novelId = novelId,
    url = "/chapter/$index",
    name = "Chapter $index",
    scanlator = null,
    chapterNumber = index.toDouble(),
    dateUpload = null,
    sourceOrder = index.toLong(),
    memo = JsonObject(emptyMap()),
    read = false,
    bookmark = false,
    finishedAt = null,
    dateFetch = fetchedAt,
    blockCount = null,
    removedAt = null,
    provisional = false,
    position = ChapterPosition.START,
)

/** Stores a novel, in the library from [FAVORITE_TIME] when [favorite]. */
suspend fun DatabaseFixture.novel(title: String = "A River", sourceId: Long = 1, favorite: Boolean = true): Novel {
    val novels = NovelRepository(handler)
    val novel = novels.insertNetworkNovel(listOf(networkNovel(title, sourceId))).single()

    if (!favorite) return novel

    novels.update(NovelUpdate(novel.id) { favoriteAt = FAVORITE_TIME })

    return novels.getNovelById(novel.id)
}

/** Stores [count] chapters of [novelId] as a site lists them, numbered from 1. */
suspend fun DatabaseFixture.chapters(novelId: Long, count: Int, fetchedAt: Instant = SEED_TIME): List<Chapter> =
    ChapterListRepository(handler).updateFromRemote(
        ChapterListChange(added = (1..count).map { networkChapter(novelId, it, fetchedAt) }),
    )
