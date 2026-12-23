package com.novelrealm.mobile.feature.history.overview

import app.cash.sqldelight.db.QueryResult
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterListChange
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapterlookup.GetChapter
import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.history.GetHistory
import com.novelrealm.mobile.core.data.history.GetNextChapters
import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.data.history.HistoryUpdate
import com.novelrealm.mobile.core.data.history.HistoryWithRelations
import com.novelrealm.mobile.core.data.history.RemoveHistory
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novellookup.GetNovel
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.SEED_TIME
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.history.rows.HistoryUiModel
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val COUNT = 3

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    /** Two novels of three chapters, the first chapter of « A River » then of « Bright Sea » read, an hour apart. */
    private class Shelf(val fixture: DatabaseFixture, val river: List<Chapter>, val sea: List<Chapter>,
        computation: CoroutineDispatcher) {
        val history = HistoryRepository(fixture.handler)

        val viewModel by lazy {
            HistoryViewModel(GetHistory(history, computation), GetNextChapters(
                GetChaptersByNovelId(ChapterRepository(fixture.handler)), GetNovel(NovelRepository(fixture.handler)),
                history, GetChapter(ChapterRepository(fixture.handler))), RemoveHistory(history))
        }

        suspend fun read(chapter: Chapter, hoursLater: Int) {
            ChapterRepository(fixture.handler).setRead(listOf(chapter.id), read = true)
            history.upsertHistory(HistoryUpdate(chapter.id, SEED_TIME + hoursLater.hours, 60))
        }
    }

    /** Three chapters of a new novel listed as a site lists them, the newest first, returned in reading order. */
    private suspend fun DatabaseFixture.readingOrder(title: String): List<Chapter> {
        val novelId = novel(title).id

        return ChapterListRepository(handler).updateFromRemote(ChapterListChange(added = (1..COUNT).map {
            networkChapter(novelId, it).copy(sourceOrder = (COUNT - it).toLong())
        })).sortedBy { it.chapterNumber }
    }

    /** The shelf, its view model opened once [prepare] ran on its database. */
    private suspend fun TestScope.shelf(
        computation: CoroutineDispatcher = mainDispatcherRule.dispatcher,
        prepare: DatabaseFixture.() -> Unit = {},
    ): Shelf {
        val fixture = DatabaseFixture.open()
        val shelf = Shelf(fixture, fixture.readingOrder("A River"), fixture.readingOrder("Bright Sea"), computation)

        shelf.read(shelf.river[0], 0)
        shelf.read(shelf.sea[0], 1)
        fixture.prepare()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { shelf.viewModel.uiState.collect {} }

        return shelf
    }

    private suspend fun HistoryViewModel.readings(predicate: (List<HistoryWithRelations>) -> Boolean) =
        uiState.first { it.list?.let { rows -> predicate(rows.readings()) } == true }.list.orEmpty().readings()

    private fun List<HistoryUiModel>.readings() = filterIsInstance<HistoryUiModel.Item>().map { it.item }

    /** Drops the view History reads, so that reading it fails, and returns the statement that creates it again. */
    private fun DatabaseFixture.dropHistoryView(): String {
        val create = driver.executeQuery(null, "SELECT sql FROM sqlite_master WHERE name = 'historyView'", { cursor ->
            cursor.next()
            QueryResult.Value(checkNotNull(cursor.getString(0)))
        }, 0).value

        driver.execute(null, "DROP VIEW historyView", 0)

        return create
    }

    @Test
    fun theRowsAreBuiltOnTheComputationDispatcher() = runTest {
        val computation = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val viewModel = shelf(computation).viewModel

        viewModel.readings { it.size == 2 }

        assertTrue(computation.dispatches > 0)
    }

    @Test
    fun theReadingsAreTheNewestFirstAndTheSearchNarrowsThem() = runTest {
        val viewModel = shelf().viewModel

        assertEquals(listOf("Bright Sea", "A River"), viewModel.readings { it.size == 2 }.map { it.title })

        viewModel.onAction(HistoryAction.Search("BRIGHT"))

        assertEquals(listOf("Bright Sea"), viewModel.readings { it.size == 1 }.map { it.title })
        assertEquals("BRIGHT", viewModel.uiState.value.searchQuery)
    }

    @Test
    fun aReadingResumesAtTheChapterAfterTheOneReadThrough() = runTest {
        val shelf = shelf()
        val reading = shelf.viewModel.readings { it.size == 2 }.last()

        shelf.viewModel.onAction(HistoryAction.Resume(reading.novelId, reading.chapterId))

        assertEquals(shelf.river[1].id, shelf.viewModel.uiState.first { it.openChapterId != null }.openChapterId)

        shelf.viewModel.onAction(HistoryAction.Opened)

        assertNull(shelf.viewModel.uiState.value.openChapterId)
    }

    @Test
    fun aNewTapOnTheTabResumesAtTheChapterAfterTheLastReading() = runTest {
        val shelf = shelf()

        shelf.viewModel.readings { it.size == 2 }
        shelf.viewModel.onAction(HistoryAction.ResumeLast)

        assertEquals(shelf.sea[1].id, shelf.viewModel.uiState.first { it.openChapterId != null }.openChapterId)
    }

    @Test
    fun aFailedReadIsShownAndTheNextSearchReadsAgain() = runTest {
        lateinit var create: String
        val shelf = shelf { create = dropHistoryView() }
        val failed = shelf.viewModel.uiState.first { it.list != null && it.notices.isNotEmpty() }
        val notice = failed.notices.single()

        assertTrue(failed.list.orEmpty().isEmpty())
        assertEquals(UiText.Resource(R.string.history_load_failed_message), notice.message)
        shelf.viewModel.onAction(HistoryAction.NoticeShown(notice.id))

        shelf.fixture.driver.execute(null, create, 0)
        shelf.viewModel.onAction(HistoryAction.Search("river"))

        assertEquals(listOf("A River"), shelf.viewModel.readings { it.size == 1 }.map { it.title })
        assertTrue(shelf.viewModel.uiState.value.notices.isEmpty())
    }

    @Test
    fun aReadingOfTheLastChapterSaysNoNextChapterWasFound() = runTest {
        val shelf = shelf()

        shelf.read(shelf.river[2], 2)

        val reading = shelf.viewModel.readings { list -> list.any { it.chapterId == shelf.river[2].id } }.first()

        shelf.viewModel.onAction(HistoryAction.Resume(reading.novelId, reading.chapterId))

        val notice = shelf.viewModel.uiState.first { it.notices.isNotEmpty() }.notices.single()

        assertEquals(UiText.Resource(R.string.history_no_next_chapter_message), notice.message)
        assertNull(shelf.viewModel.uiState.value.openChapterId)

        shelf.viewModel.onAction(HistoryAction.NoticeShown(notice.id))

        assertEquals(emptyList<Any>(), shelf.viewModel.uiState.value.notices)
    }

    @Test
    fun aReadingIsRemovedAloneOrWithItsWholeNovel() = runTest {
        val shelf = shelf()
        val sea = shelf.viewModel.readings { it.size == 2 }.first()

        shelf.viewModel.onAction(HistoryAction.ShowDialog(HistoryDialog.Delete(sea)))
        assertEquals(HistoryDialog.Delete(sea), shelf.viewModel.uiState.value.dialog)

        shelf.viewModel.onAction(HistoryAction.Remove(sea, everything = false))

        assertEquals(listOf("A River"), shelf.viewModel.readings { it.size == 1 }.map { it.title })
        assertNull(shelf.viewModel.uiState.value.dialog)

        shelf.read(shelf.river[1], 3)

        val river = shelf.viewModel.readings { list -> list.single().chapterId == shelf.river[1].id }.single()

        shelf.viewModel.onAction(HistoryAction.Remove(river, everything = true))

        assertEquals(emptyList<HistoryWithRelations>(), shelf.viewModel.readings { it.isEmpty() })
        assertTrue(shelf.viewModel.uiState.value.notices.isEmpty())
    }

    @Test
    fun clearingTheHistoryEmptiesItAndSaysSo() = runTest {
        val shelf = shelf()

        shelf.viewModel.readings { it.size == 2 }
        shelf.viewModel.onAction(HistoryAction.ShowDialog(HistoryDialog.DeleteAll))
        shelf.viewModel.onAction(HistoryAction.RemoveAll)

        val cleared = shelf.viewModel.uiState.first { it.list?.isEmpty() == true && it.notices.isNotEmpty() }

        assertEquals(UiText.Resource(R.string.history_cleared_message), cleared.notices.single().message)
        assertNull(cleared.notices.single().actionLabel)
        assertNull(cleared.dialog)
    }

    @Test
    fun resumingAnEmptyHistoryReplacesTheClearConfirmation() = runTest {
        val model = shelf().viewModel
        model.readings { it.size == 2 }
        model.onAction(HistoryAction.RemoveAll)

        val cleared = model.uiState.first { it.list?.isEmpty() == true && it.notices.isNotEmpty() }.notices.single()
        model.onAction(HistoryAction.ResumeLast)

        val latest = model.uiState.first { state -> state.notices.any { it.id != cleared.id } }
        model.onAction(HistoryAction.NoticeShown(cleared.id))

        assertEquals(UiText.Resource(R.string.history_no_next_chapter_message), latest.notices.single().message)
        assertEquals(latest.notices, model.uiState.value.notices)
    }

    @Test
    fun aFailedClearingKeepsTheHistoryAndSaysSo() = runTest {
        val shelf = shelf()

        shelf.viewModel.readings { it.size == 2 }
        shelf.fixture.driver.execute(null, "DROP TABLE history_clear", 0)
        shelf.viewModel.onAction(HistoryAction.RemoveAll)

        val failed = shelf.viewModel.uiState.first { it.notices.isNotEmpty() }

        assertEquals(UiText.Resource(R.string.history_clear_failed_message), failed.notices.single().message)
        assertEquals(2, failed.list.orEmpty().readings().size)
    }
}

/** Runs its work on [delegate], counting each dispatch. */
private class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
    var dispatches = 0

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        dispatches++
        delegate.dispatch(context, block)
    }
}
