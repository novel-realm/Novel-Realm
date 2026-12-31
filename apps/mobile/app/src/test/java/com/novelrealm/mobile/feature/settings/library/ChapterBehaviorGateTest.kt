package com.novelrealm.mobile.feature.settings.library

import com.novelrealm.mobile.core.data.chaptersync.ChapterSyncHarness
import com.novelrealm.mobile.core.data.source.PagedSource
import com.novelrealm.mobile.core.data.source.siteChapters
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterBehaviorGateTest {
    @Test
    fun onlyTheFetchChoiceMarksANewCopyOfAReadChapter() = runTest {
        val sync = ChapterSyncHarness(DatabaseFixture.open())
        val novel = sync.listedBefore(sync.fixture.novel())
        val first = sync.fixture.chapters(novel.id, 1).single()
        val original = siteChapters(1..1).single()
        val second = original.copy(url = "/second")
        val third = original.copy(url = "/third")
        val choices = sync.preferences.markDuplicateReadChapterAsRead

        sync.chapters.setRead(listOf(first.id), read = true)
        choices.set(setOf(LibraryPreferences.MARK_DUPLICATE_CHAPTER_READ_EXISTING))
        sync.list(novel, PagedSource(listOf(listOf(second, original))))

        choices.set(setOf(LibraryPreferences.MARK_DUPLICATE_CHAPTER_READ_NEW))
        sync.list(novel, PagedSource(listOf(listOf(third, second, original))))

        val rows = sync.chapters.getChaptersByNovelId(novel.id).associateBy { it.url }

        assertFalse(rows.getValue(second.url).read)
        assertTrue(rows.getValue(third.url).read)
    }
}
