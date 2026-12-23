package com.novelrealm.mobile.feature.updates.selection

import androidx.lifecycle.ViewModelStore
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.PositionRepository
import com.novelrealm.mobile.core.data.chapterlookup.GetChapter
import com.novelrealm.mobile.core.data.chaptermark.SetReadStatus
import com.novelrealm.mobile.core.data.chaptermark.UpdateChapter
import com.novelrealm.mobile.core.data.download.DownloadTestbed
import com.novelrealm.mobile.core.data.download.listing.ChapterDownloads
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class UpdatesSelectionViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun TestScope.viewModel(fixture: DatabaseFixture, downloads: DownloadTestbed =
        DownloadTestbed.over(fixture, backgroundScope, mainDispatcherRule.dispatcher)): UpdatesSelectionViewModel {
        val repository = ChapterRepository(fixture.handler)

        return UpdatesSelectionViewModel(GetChapter(repository), SetReadStatus(repository), UpdateChapter(repository),
            ChapterDownloads(downloads.manager))
    }

    @Test
    fun aChangeStartedGoesOnWhenTheScreenCloses() = runTest {
        val fixture = DatabaseFixture.open()
        val chapters = fixture.chapters(fixture.novel().id, 3)
        val repository = ChapterRepository(fixture.handler)
        val cleaned = mutableListOf<Long>()
        val setReadStatus = SetReadStatus(repository) { marked ->
            delay(1.minutes)
            cleaned += marked.map { it.id }
        }

        val downloads = DownloadTestbed.over(fixture, backgroundScope, mainDispatcherRule.dispatcher)
        val screen = ViewModelStore()
        val viewModel = UpdatesSelectionViewModel(GetChapter(repository), setReadStatus, UpdateChapter(repository),
            ChapterDownloads(downloads.manager))

        screen.put("selection", viewModel)
        viewModel.onAction(UpdatesSelectionAction.MarkRead(chapters.map { it.id }, read = true))
        screen.clear()
        viewModel.uiState.first { !it.writing }

        assertEquals(chapters.map { it.id }, cleaned)
        assertTrue(chapters.all { repository.getChapterById(it.id)?.read == true })
    }

    @Test
    fun theSelectedChaptersAreMarkedReadThenUnreadAndBookmarked() = runTest {
        val fixture = DatabaseFixture.open()
        val (first, second, third) = fixture.chapters(fixture.novel().id, 3)
        val repository = ChapterRepository(fixture.handler)
        val viewModel = viewModel(fixture)
        val marks = suspend {
            listOf(first, second, third).map {
                checkNotNull(repository.getChapterById(it.id)).let { c -> c.read to c.bookmark }
            }
        }

        viewModel.onAction(UpdatesSelectionAction.MarkRead(listOf(first.id, second.id), read = true))
        viewModel.uiState.first { !it.writing }
        assertEquals(listOf(true to false, true to false, false to false), marks())

        viewModel.onAction(UpdatesSelectionAction.MarkRead(listOf(second.id), read = false))
        viewModel.onAction(UpdatesSelectionAction.Bookmark(listOf(third.id), bookmark = true))
        viewModel.uiState.first { !it.writing }
        assertEquals(listOf(true to false, false to false, false to true), marks())

        viewModel.onAction(UpdatesSelectionAction.Bookmark(listOf(third.id), bookmark = false))
        viewModel.uiState.first { !it.writing }
        assertEquals(false, repository.getChapterById(third.id)?.bookmark)
    }

    @Test
    fun theSelectedChaptersAreDownloadedThenTheirDownloadsDeleted() = runTest {
        val fixture = DatabaseFixture.open()
        val downloads = DownloadTestbed.over(fixture, backgroundScope, mainDispatcherRule.dispatcher)
        val (novel, chapters) = downloads.novelWithChapters(2)
        val viewModel = viewModel(fixture, downloads)

        viewModel.onAction(UpdatesSelectionAction.Download(chapters.map { it.id }, retry = false))
        viewModel.uiState.first { !it.writing }
        advanceTimeBy(2.minutes)
        runCurrent()

        assertTrue(chapters.all { downloads.fileOf(novel, it).isFile })

        viewModel.onAction(UpdatesSelectionAction.Delete(listOf(chapters.first().id)))
        viewModel.uiState.first { !it.writing }

        assertEquals(listOf(false, true), chapters.map { downloads.fileOf(novel, it).isFile })
    }

    @Test
    fun aChapterStartedAndMarkedUnreadGoesBackToItsStart() = runTest {
        val fixture = DatabaseFixture.open()
        val chapter = fixture.chapters(fixture.novel().id, 1).single()
        val positions = PositionRepository(fixture.handler)
        val viewModel = viewModel(fixture)

        positions.setPosition(chapter.id, ChapterPosition(4, 5_000))
        viewModel.onAction(UpdatesSelectionAction.MarkRead(listOf(chapter.id), read = false))
        viewModel.uiState.first { !it.writing }

        assertEquals(ChapterPosition.START, positions.getPosition(chapter.id))
    }
}
