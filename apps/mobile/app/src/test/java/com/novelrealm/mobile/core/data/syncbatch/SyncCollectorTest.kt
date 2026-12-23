package com.novelrealm.mobile.core.data.syncbatch

import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.data.history.HistoryUpdate
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.data.syncrun.SITE
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.core.database.novel
import kotlin.time.Clock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val DEVICE_ID = "00000000-0000-4000-8000-000000000001"

/** The version of a row the app never changed, at which these tests refuse it. */
private const val VERSION = 0L

/**
 * A row the server refused waits until it changes again, and never takes the place of a row that can go: a batch full
 * of refused rows would send nothing, and the rows after them would never leave the phone.
 */
class SyncCollectorTest {

    @Test
    fun refusedNovelsFillingABatchLeaveItToTheNovelAfterThem() = runTest {
        val fixture = DatabaseFixture.open()
        val sourceId = SourceRepository(fixture.handler).ensureSource(SITE)
        val novels = NovelRepository(fixture.handler)
            .insertNetworkNovel((0..SyncLimits.NOVELS).map { networkNovel("Novel $it", sourceId) })
            .sortedBy { it.id }

        fixture.markAllDirty("novel")
        fixture.refuse(RejectedEntity.NOVEL, novels.dropLast(1).map { novelKey(SITE, it.url) })

        val batch = fixture.collect()

        assertEquals(listOf(novels.last().url), batch.request.novels.map { it.url })
    }

    @Test
    fun refusedChaptersFillingABatchLeaveItToTheChapterAfterThem() = runTest {
        val fixture = DatabaseFixture.open()
        val sourceId = SourceRepository(fixture.handler).ensureSource(SITE)
        val novel = fixture.novel("River", sourceId, favorite = false)
        val chapters = fixture.chapters(novel.id, SyncLimits.CHAPTERS + 1).sortedBy { it.id }

        fixture.markAllDirty("chapter")
        fixture.refuse(RejectedEntity.CHAPTER, chapters.dropLast(1).map { chapterKey(SITE, novel.url, it.url) })

        val batch = fixture.collect()

        assertEquals(listOf(chapters.last().url), batch.request.novels.flatMap { it.chapters }.map { it.url })
    }

    @Test
    fun theChaptersOfARefusedNovelLeaveTheBatchToTheChaptersOfTheNextNovel() = runTest {
        val fixture = DatabaseFixture.open()
        val sourceId = SourceRepository(fixture.handler).ensureSource(SITE)
        val refused = fixture.novel("Refused", sourceId, favorite = false)
        val next = fixture.novel("Next", sourceId, favorite = false)

        fixture.chapters(refused.id, SyncLimits.CHAPTERS)
        fixture.chapters(next.id, 1)
        fixture.markAllDirty("chapter")
        fixture.refuse(RejectedEntity.NOVEL, listOf(novelKey(SITE, refused.url)))

        val batch = fixture.collect()

        assertEquals(listOf(next.url to 1), batch.request.novels.map { it.url to it.chapters.size })
    }

    @Test
    fun aReadingTimeAClockSetBackLeftBelowZeroIsSentAsNone() = runTest {
        val fixture = DatabaseFixture.open()
        val sourceId = SourceRepository(fixture.handler).ensureSource(SITE)
        val chapter = fixture.chapters(fixture.novel("River", sourceId).id, 1).single()

        HistoryRepository(fixture.handler).upsertHistory(HistoryUpdate(chapter.id, Clock.System.now(), -1_191_553))

        val batch = fixture.collect()

        assertEquals(listOf(0L), batch.request.novels.flatMap { it.chapters }.map { it.durationAdd })
        assertEquals(listOf(0L), batch.sent.chapters.map { it.duration })
    }

    private fun DatabaseFixture.markAllDirty(table: String) {
        driver.execute(null, "UPDATE $table SET sync_dirty = 1", 0)
    }

    private suspend fun DatabaseFixture.refuse(entity: String, keys: List<String>) = handler.write {
        keys.forEach { database.sync_rejectionQueries.upsert(entity, it, "refused", false, VERSION, 0) }
    }

    private suspend fun DatabaseFixture.collect(): CollectedBatch =
        handler.await { SyncCollector().collect(this, BatchHeader(1, DEVICE_ID, null, null)) }
}
