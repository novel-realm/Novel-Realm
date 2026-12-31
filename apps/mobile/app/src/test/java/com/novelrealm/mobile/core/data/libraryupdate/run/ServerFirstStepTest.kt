package com.novelrealm.mobile.core.data.libraryupdate.run

import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.chaptermark.SetReadStatus
import com.novelrealm.mobile.core.data.chaptersync.ChapterSyncHarness
import com.novelrealm.mobile.core.data.chaptersync.ServerChapter
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerFirstStepTest {
    @Test
    fun aDuplicateArrivingBeforeTheSiteListIsReadAndNotAnnouncedWhenRequested() = runTest {
        val sync = ChapterSyncHarness(DatabaseFixture.open())
        val novel = sync.listedBefore(sync.fixture.novel())
        val first = sync.fixture.chapters(novel.id, 1).single()
        val update = ServerChapterUpdate(sync.insertServerChapters, GetChaptersByNovelId(sync.chapters),
            SetReadStatus(sync.chapters), sync.preferences)
        val copy = ServerChapter("/copy", "Chapter 1", 1.0, 2, 2, sync.startsAt)
        val next = ServerChapter("/next", "Chapter 2", 2.0, 3, 3, sync.startsAt)

        sync.chapters.setRead(listOf(first.id), read = true)
        sync.preferences.markDuplicateReadChapterAsRead.set(setOf(LibraryPreferences.MARK_DUPLICATE_CHAPTER_READ_NEW))

        val announced = update.await(novel.id, listOf(copy, next))

        assertEquals(listOf(next.url), announced.map { it.url })
        assertTrue(sync.chapters.getChaptersByNovelId(novel.id).single { it.url == copy.url }.read)
    }
}
