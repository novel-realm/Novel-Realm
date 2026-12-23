package com.novelrealm.mobile.core.data.seed

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.source.novel.UpdateStrategy
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.serialization.json.JsonObject

private val NO_MEMO = JsonObject(emptyMap())

/** A novel as a source would list it, before it is stored. */
internal fun novelOf(sourceId: Long, url: String, title: String) = Novel(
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
    memo = NO_MEMO,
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

/** A chapter as a source would list it, before it is stored. */
internal fun chapterOf(novelId: Long, url: String, number: Int, fetchedAt: Instant = Clock.System.now()) = Chapter(
    id = -1,
    novelId = novelId,
    url = url,
    name = "Chapter $number",
    scanlator = null,
    chapterNumber = number.toDouble(),
    dateUpload = null,
    sourceOrder = 0,
    memo = NO_MEMO,
    read = false,
    bookmark = false,
    finishedAt = null,
    dateFetch = fetchedAt,
    blockCount = null,
    removedAt = null,
    provisional = false,
    position = ChapterPosition.START,
)

private const val TEXT_PARAGRAPHS = 60
private const val PARAGRAPH_SENTENCES = 4
private val SENTENCES = listOf(
    "The rain had not stopped since the caravan left the river city.",
    "She counted the lanterns along the wall and found one missing.",
    "Nobody in the guild hall remembered the name he gave at the gate.",
    "The old map showed a road where the forest now stood.",
    "He folded the letter twice and slid it under the loose stone.",
    "A bell rang somewhere below the tower, slow and out of tune.",
    "The innkeeper set down two cups and did not ask for coin.",
)

/** The text of the made-up chapter [number]: paragraphs long enough for the reader to scroll, one per line. */
internal fun chapterText(number: Int): String = (0 until TEXT_PARAGRAPHS).joinToString("\n") { paragraph ->
    (0 until PARAGRAPH_SENTENCES).joinToString(" ") { SENTENCES[(number + paragraph + it) % SENTENCES.size] }
}.let { "Chapter $number\n$it" }
