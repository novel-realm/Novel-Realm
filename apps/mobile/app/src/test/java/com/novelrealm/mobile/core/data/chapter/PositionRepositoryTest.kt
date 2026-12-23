package com.novelrealm.mobile.core.data.chapter

import app.cash.sqldelight.async.coroutines.awaitAsOne
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PositionRepositoryTest {

    @Test
    fun aPositionIsStampedAndMarkedForTheSyncAtEachSave() = runTest {
        val fixture = DatabaseFixture.open()
        val chapter = fixture.chapters(fixture.novel().id, 1).single()
        val repository = PositionRepository(fixture.handler)

        assertNull(repository.getPosition(chapter.id))

        repository.setPosition(chapter.id, ChapterPosition(3, 2_500))
        repository.setPosition(chapter.id, ChapterPosition(4, 0))

        val row = fixture.database.chapter_positionQueries.getPosition(chapter.id).awaitAsOne()

        assertEquals(ChapterPosition(4, 0), repository.getPosition(chapter.id))
        assertEquals(fixture.profiles.current().hlc.last(), row.modified_at)
        assertTrue(row.sync_dirty)
        assertEquals(2L, row.sync_version)
    }

    @Test
    fun thePositionOfAChapterItsSiteDroppedMeanwhileIsLeftOut() = runTest {
        val fixture = DatabaseFixture.open()
        val chapter = fixture.chapters(fixture.novel().id, 1).single()
        val repository = PositionRepository(fixture.handler)

        fixture.database.chapterQueries.deleteUnmarked(listOf(chapter.id))
        repository.setPosition(chapter.id, ChapterPosition(3, 2_500))

        assertNull(repository.getPosition(chapter.id))
    }
}
