package com.novelrealm.mobile.core.data.chaptermark

import app.cash.sqldelight.async.coroutines.awaitAsList
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.data.history.HistoryUpdate
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class FinishChapterTest {

    @Test
    fun aChapterReadAgainShowsItsLastFinishAndKeepsEachForTheServer() = runTest {
        val fixture = DatabaseFixture.open()
        val chapters = ChapterRepository(fixture.handler)
        val chapter = fixture.chapters(fixture.novel().id, 1).single()
        val first = Instant.parse("2025-12-20T20:00:00Z")
        var now = first
        var finishes = 0
        val clock = object : Clock {
            override fun now(): Instant = now
        }

        val finish = FinishChapter(chapters, { finishes++ }, clock)

        finish.await(chapter.id)

        assertEquals(first, chapters.getChapterById(chapter.id)!!.finishedAt)

        now = first + 367.days
        finish.await(chapter.id)

        assertEquals(now, chapters.getChapterById(chapter.id)!!.finishedAt)
        assertEquals(listOf(first, now).map { it.toEpochMilliseconds() }, fixture.finishes())
        assertEquals(2, finishes)
    }

    @Test
    fun aChapterReadBeforeItsFirstFinishKeepsTheDayItWasReadFirst() = runTest {
        val fixture = DatabaseFixture.open()
        val chapters = ChapterRepository(fixture.handler)
        val (marked, markedThenOpened, openedThenMarked) = fixture.chapters(fixture.novel().id, 3)
        val history = HistoryRepository(fixture.handler)

        chapters.setRead(listOf(marked.id, markedThenOpened.id, openedThenMarked.id), true)

        val mark = Instant.fromEpochMilliseconds(fixture.readStamp(marked.id))
        val now = mark + 2.days
        val finish = FinishChapter(chapters, clock = object : Clock {
            override fun now(): Instant = now
        })

        history.upsertHistory(HistoryUpdate(markedThenOpened.id, mark + 1.days, 0))
        history.upsertHistory(HistoryUpdate(openedThenMarked.id, mark - 1.days, 0))

        val kept = listOf(marked, markedThenOpened, openedThenMarked).map { chapter ->
            repeat(2) { finish.await(chapter.id) }

            fixture.finishes(chapter.id)
        }

        assertEquals(listOf(listOf(mark, now), listOf(mark, now), listOf(mark - 1.days, now))
            .map { dates -> dates.map { it.toEpochMilliseconds() } }, kept)
    }

    @Test
    fun aChapterItsSiteDroppedWhileTheMemberReadItIsFinishedWithoutAFailure() = runTest {
        val fixture = DatabaseFixture.open()
        val chapter = fixture.chapters(fixture.novel().id, 1).single()

        fixture.handler.write { database.chapterQueries.removeChaptersWithIds(listOf(chapter.id)) }
        FinishChapter(ChapterRepository(fixture.handler)).await(chapter.id)

        assertEquals(emptyList<Long>(), fixture.finishes())
    }

    private suspend fun DatabaseFixture.readStamp(chapterId: Long): Long = handler.await {
        chapterQueries.getMarkStamps(listOf(chapterId)).awaitAsList().single().user_read_modified_at
    }

    private suspend fun DatabaseFixture.finishes(chapterId: Long? = null): List<Long> = handler.await {
        chapter_finishQueries.getAll().awaitAsList()
            .filter { chapterId == null || it.chapter_id == chapterId }.map { it.finished_at }
    }
}
