package com.novelrealm.mobile.core.data.syncapply

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.client.model.SyncChapterPull
import com.novelrealm.client.model.SyncSnapshot
import com.novelrealm.mobile.core.data.source.novel.UpdateStrategy
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.database.write.WriteScope
import kotlin.math.floor
import kotlin.time.Instant
import kotlinx.serialization.json.JsonObject

/** The source a pulled novel is stored under: the family the server names it by, a stub until the index lists it. */
internal suspend fun WriteScope.sourceOf(family: String): Long {
    val id = HttpSource.generateId(family)

    database.sourceQueries.insertStub(id, family)

    return id
}

/**
 * The local row of a novel a pull names, made from its snapshot when the profile does not hold it yet: not initialized,
 * so that its screen fetches the details and the chapters from the site. A snapshot never overwrites a row the profile
 * already holds; it only gives a cover to a row made from an earlier snapshot without one, until the site answers.
 */
internal suspend fun WriteScope.resolveNovel(family: String, url: String, snapshot: SyncSnapshot): Long {
    val sourceId = sourceOf(family)
    val held = database.novelQueries.getNovelByUrlAndSource(sourceId, url).awaitAsOneOrNull()

    if (held != null) {
        snapshot.cover?.let { database.sync_applyQueries.fillSnapshotCover(it, held.id) }

        return held.id
    }

    return database.novelQueries.insertNetworkNovel(
        sourceId = sourceId,
        remoteUrl = url,
        remoteTitle = snapshot.title,
        remoteAuthor = snapshot.author,
        remoteArtist = null,
        remoteDescription = null,
        remoteGenre = null,
        remoteAltTitles = null,
        remoteStatus = snapshot.status?.toLong() ?: 0,
        remoteCover = snapshot.cover,
        remoteUpdateStrategy = UpdateStrategy.ALWAYS_UPDATE,
        remoteMemo = JsonObject(emptyMap()),
        userChapterFlags = 0,
        stateInitialized = false,
        remoteVariantId = null,
        updateTitle = false,
        updateCover = false,
        updateDetails = false,
    ).awaitAsOne().id
}

/**
 * The local rows of the chapters a pull names, by address. A chapter the profile does not hold yet is made provisional,
 * ranked by its number the newest first, as the server's list ranks by its order, so that the chapters of two pages
 * fall in place together, and dated before [newestFetch] so that the back catalogue of a novel another device kept
 * never shows as news here; the site's list completes it later.
 */
internal suspend fun WriteScope.resolveChapters(
    novelId: Long,
    chapters: List<SyncChapterPull>,
    newestFetch: Long,
): Map<String, Long> {
    if (chapters.isEmpty()) return emptyMap()

    val held = database.chapterQueries.getChaptersByNovelIdAndUrls(novelId, chapters.map { it.url }).awaitAsList()
        .associate { it.remote_url to it.id }
    val missing = chapters.filter { it.url !in held }.sortedByDescending { it.number }
    val made = missing.mapIndexedNotNull { index, chapter ->
        database.chapterQueries.insert(
            novelId = novelId,
            remoteUrl = chapter.url,
            remoteName = chapter.name,
            remoteScanlator = null,
            remoteChapterNumber = chapter.number,
            remoteDateUpload = null,
            remoteOrder = -floor(chapter.number).toLong(),
            remoteMemo = JsonObject(emptyMap()),
            stateDateFetch = Instant.fromEpochMilliseconds(newestFetch - index),
            stateProvisional = true,
        ).awaitAsOneOrNull()?.let { chapter.url to it }
    }

    return held + made
}

/** The rows of a novel another profile copied in: this profile pushes them, whichever value won. */
internal suspend fun WriteScope.markCopied(novelId: Long, chapterIds: Collection<Long>) {
    val queries = database.sync_applyQueries

    queries.markCopiedNovel(novelId)
    queries.markCopiedMemberships(novelId)
    chapterIds.forEach { chapterId ->
        queries.markCopiedChapter(chapterId)
        queries.markCopiedPosition(chapterId)
        queries.markCopiedReading(chapterId)
    }

    markDirty()
}

/** A category or a preference another profile copied in. */
internal suspend fun WriteScope.markCopiedSetting(categoryUuid: String?, preferenceKey: String?) {
    categoryUuid?.let { database.sync_applyQueries.markCategoryDirty(it) }
    preferenceKey?.let { database.sync_applyQueries.markPreferenceDirty(it) }
    markDirty()
}

/** A copied profile's reading time it had not sent: this one sends it. */
internal suspend fun WriteScope.addUnsentDuration(chapterId: Long, duration: Long) {
    if (duration > 0) database.sync_applyQueries.addUnsyncedDuration(duration, chapterId)
}
