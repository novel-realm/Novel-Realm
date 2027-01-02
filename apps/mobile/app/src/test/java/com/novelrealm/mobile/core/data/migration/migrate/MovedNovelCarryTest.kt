package com.novelrealm.mobile.core.data.migration.migrate

import app.cash.sqldelight.async.coroutines.awaitAsList
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.data.history.HistoryUpdate
import com.novelrealm.mobile.core.data.novel.NovelMove
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.SEED_TIME
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val OLD_SITE = "royalroad"
private const val TARGET_SITE = "novelbin"

/** The sites, the novels and the readings of a phone, and the carry that follows its syncs. */
private class CarryBed(val fixture: DatabaseFixture) {
    val chapters = ChapterRepository(fixture.handler)
    val novels = NovelRepository(fixture.handler)
    val carry = MovedNovelCarry(fixture.handler)

    suspend fun addSite(site: String): Long = HttpSource.generateId(site).also { id ->
        fixture.handler.write { database.sourceQueries.upsert(id, site, site, site, "en", true) }
    }

    suspend fun read(chapterId: Long) {
        chapters.update(ChapterUpdate(chapterId) { read = true })
        HistoryRepository(fixture.handler).upsertHistory(HistoryUpdate(chapterId, SEED_TIME, 60_000))
    }

    suspend fun marks(novelId: Long) = chapters.getChaptersByNovelId(novelId).sortedBy { it.chapterNumber }
        .map { it.read to it.bookmark }

    suspend fun readings(novelId: Long) = fixture.handler.await {
        historyQueries.getStampedReadings(novelId).awaitAsList().sortedBy { it.chapterNumber }
    }

    /** A novel moved to another site then back to the first one, where it is still in the library when [kept]. */
    suspend fun movedAndBack(kept: Boolean): Pair<Long, Long> {
        val first = fixture.novel("River", addSite(OLD_SITE), favorite = kept)
        val second = fixture.novel("River", addSite(TARGET_SITE), favorite = false)

        novels.update(NovelUpdate(first.id) { movedTo = NovelMove(TARGET_SITE, second.url) })
        novels.update(NovelUpdate(second.id) { movedTo = NovelMove(OLD_SITE, first.url) })

        listOf(first, second).forEach { novel ->
            fixture.chapters(novel.id, 3)
            novels.update(NovelUpdate(novel.id) { chapterListCompleteAt = SEED_TIME })
        }

        return first.id to second.id
    }
}

/** The migration record pulled from another device: what the member did on the old novel after the move follows it. */
class MovedNovelCarryTest {

    @Test
    fun theMarksAndReadingsMadeOnTheOldNovelAfterTheMoveGoToTheTargetOnce() = runTest {
        val bed = CarryBed(DatabaseFixture.open())
        val old = bed.fixture.novel("Old", favorite = false)
        val oldChapters = bed.fixture.chapters(old.id, 3)
        val target = bed.fixture.novel("Old", bed.addSite(TARGET_SITE))
        val targetChapters = bed.fixture.chapters(target.id, 3)

        bed.chapters.update(ChapterUpdate(oldChapters[0].id) { bookmark = true })
        bed.novels.update(NovelUpdate(old.id) { movedTo = NovelMove(TARGET_SITE, old.url) })
        bed.novels.update(NovelUpdate(target.id) { chapterListCompleteAt = SEED_TIME })
        bed.read(oldChapters[1].id)

        bed.carry.carry()
        bed.chapters.update(ChapterUpdate(targetChapters[0].id) { read = false })
        bed.carry.carry()

        assertEquals(listOf(false to false, true to false, false to false), bed.marks(target.id))
        assertEquals(listOf(null, SEED_TIME, null), bed.readings(target.id).map { it.readAt })
    }

    @Test
    fun whatIsReadOnANovelBackInTheLibraryStaysOnIt() = runTest {
        val bed = CarryBed(DatabaseFixture.open())
        val (back, left) = bed.movedAndBack(kept = true)

        bed.read(bed.readings(back).first().chapterId)
        bed.carry.carry()

        assertEquals(List(3) { false to false }, bed.marks(left))
        assertEquals(List(3) { null }, bed.readings(left).map { it.readAt })
    }

    @Test
    fun aReadingTheTargetHasIsNotWrittenAgainAtEverySync() = runTest {
        val bed = CarryBed(DatabaseFixture.open())
        val (first, second) = bed.movedAndBack(kept = false)

        bed.read(bed.readings(first).first().chapterId)
        bed.carry.carry()

        val carried = bed.readings(second).first()

        bed.carry.carry()

        assertEquals(SEED_TIME, carried.readAt)
        assertEquals(carried, bed.readings(second).first())
    }
}
