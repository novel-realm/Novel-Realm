package com.novelrealm.mobile.core.data.migration.migrate

import app.cash.sqldelight.async.coroutines.awaitAsList
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.data.history.HistoryUpdate
import com.novelrealm.mobile.core.data.migration.chaptermatch.ChapterNumberMatch
import com.novelrealm.mobile.core.database.profile.DatabaseHandler

/**
 * The migration record's rule (plan 2.10.7): the marks and readings made on the old novel after its move, as another
 * device still offline made them, go to the novel it moved to, by chapter number as Mihon's migration carries them,
 * once this device holds the target's complete site list. A value goes only where the target's own is older, so that
 * the carry runs after every sync without undoing what the member did on the target since; each goes through the
 * write funnels, so the sync carries it to the other devices. A novel back in the library is no longer moved away.
 */
class MovedNovelCarry(private val handler: DatabaseHandler) {

    private val chapters = ChapterRepository(handler)
    private val history = HistoryRepository(handler)

    suspend fun carry() {
        val moves = handler.await { novelQueries.getMovedNovels().awaitAsList() }

        moves.forEach { move ->
            carryMarks(move.movedId, move.movedAt, move.targetId)
            carryReadings(move.movedId, move.movedAt, move.targetId)
        }
    }

    private suspend fun carryMarks(moved: Long, at: Long, target: Long) {
        val previous = chapters.getChaptersByNovelId(moved)
        val targets = chapters.getChaptersByNovelId(target)
        val stamps = handler.await {
            chapterQueries.getMarkStamps((previous + targets).map { it.id }).awaitAsList().associateBy { it.id }
        }

        val readSince = previous.filter { stamps.getValue(it.id).user_read_modified_at > at }
        val bookmarkSince = previous.filter { stamps.getValue(it.id).user_bookmark_modified_at > at }
        val readStamp = readSince.filter { it.read }.maxByOrNull { it.chapterNumber }
            ?.let { stamps.getValue(it.id).user_read_modified_at } ?: 0
        val reads = ChapterNumberMatch.match(readSince, targets).filter { it.read == true }.map { it.chapterId }.toSet()
        val bookmarks = ChapterNumberMatch.match(bookmarkSince, targets).mapNotNull { match ->
            match.bookmark?.let { match.chapterId to it }
        }.toMap()

        val bookmarkStamps = bookmarkSince.filter { it.isRecognizedNumber }.distinctBy { it.chapterNumber }
            .associate { it.chapterNumber to stamps.getValue(it.id).user_bookmark_modified_at }

        val updates = targets.mapNotNull { chapter ->
            val own = stamps.getValue(chapter.id)
            val read = chapter.id in reads && !chapter.read && readStamp > own.user_read_modified_at
            val bookmark = bookmarks[chapter.id]?.takeIf {
                it != chapter.bookmark && (bookmarkStamps[chapter.chapterNumber] ?: 0) > own.user_bookmark_modified_at
            }

            marks(chapter, read, bookmark)
        }

        if (updates.isNotEmpty()) chapters.updateAll(updates)
    }

    private suspend fun carryReadings(moved: Long, at: Long, target: Long) {
        val readings = handler.await { historyQueries.getStampedReadings(moved).awaitAsList() }
            .filter { it.readAt != null && it.stamp > at && it.chapterNumber >= 0 }
        val targets = handler.await { historyQueries.getStampedReadings(target).awaitAsList() }
            .filter { it.chapterNumber >= 0 }
            .associateBy { it.chapterNumber }

        readings.forEach { reading ->
            val own = targets[reading.chapterNumber] ?: return@forEach
            val readAt = reading.readAt ?: return@forEach

            // The same reading written again would take a new stamp and call for another sync, without end.
            if (reading.stamp > own.stamp && readAt != own.readAt) {
                history.upsertHistory(HistoryUpdate(own.chapterId, readAt, 0))
            }
        }
    }

    private fun marks(chapter: Chapter, read: Boolean, bookmark: Boolean?): ChapterUpdate? {
        if (!read && bookmark == null) return null

        return ChapterUpdate(chapter.id) {
            if (read) this.read = true

            bookmark?.let { this.bookmark = it }
        }
    }
}
