package com.novelrealm.mobile.core.data.chaptermark

import com.novelrealm.mobile.core.data.chapter.ChapterRepository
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
    fun aChapterReadAgainMovesToTheDayItIsFinishedAgain() = runTest {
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
        assertEquals(2, finishes)
    }
}
