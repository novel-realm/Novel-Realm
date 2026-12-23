package com.novelrealm.mobile.core.data.cleanup

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.profile.MetaKeys
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** How long the removed readings and the category tombstones are kept, so that every device has pulled them. */
val TOMBSTONE_AGE: Duration = 90.days

/** How long a novel only browsed is kept after it was last opened, or first seen by a clean-up when never opened. */
val BROWSED_AGE: Duration = 30.days

/** How often the clean-up runs at most. */
val CLEANUP_INTERVAL: Duration = 1.days

/** What a clean-up removed. */
data class CleanupReport(val readings: Long, val tombstones: Long, val novels: Long)

/**
 * The clean-up of the open profile's database: the removed readings and the category tombstones older than
 * [TOMBSTONE_AGE] once pushed, and the novels a browse left behind, never touched and not opened for [BROWSED_AGE],
 * without a downloaded chapter, which [downloaded] tells.
 */
class CleanupRepository(
    private val handler: DatabaseHandler,
    private val chapters: ChapterRepository,
    private val history: HistoryRepository,
    private val categories: NovelCategoryRepository,
    private val downloaded: suspend (novelId: Long, chapters: List<Chapter>) -> Set<Long>,
) {

    /** Whether the last clean-up ran more than [CLEANUP_INTERVAL] before [now]. */
    suspend fun isDue(now: Instant): Boolean {
        val last = handler.await { metaQueries.getValue(MetaKeys.CLEANUP_AT).awaitAsOneOrNull() }?.toLongOrNull()

        return last == null || now - Instant.fromEpochMilliseconds(last) >= CLEANUP_INTERVAL
    }

    suspend fun run(now: Instant = Clock.System.now()): CleanupReport {
        val readings = history.deleteResetHistory(now - TOMBSTONE_AGE)
        val tombstones = categories.purgeTombstones(now - TOMBSTONE_AGE)
        val stale = handler.await { novelQueries.getStaleBrowsed(now - BROWSED_AGE).awaitAsList() }
        val gone = stale.filter { id ->
            downloaded(id, chapters.getChaptersByNovelId(id, withRemoved = true)).isEmpty()
        }

        var novels = 0L

        for (ids in gone.chunked(DELETE_CHUNK)) {
            novels += handler.write { database.novelQueries.deleteStaleBrowsed(ids) }
        }

        handler.write {
            database.novelQueries.stampUnopened(now)
            database.metaQueries.setValue(MetaKeys.CLEANUP_AT, now.toEpochMilliseconds().toString())
        }

        return CleanupReport(readings, tombstones, novels)
    }

    private companion object {
        const val DELETE_CHUNK = 500
    }
}
