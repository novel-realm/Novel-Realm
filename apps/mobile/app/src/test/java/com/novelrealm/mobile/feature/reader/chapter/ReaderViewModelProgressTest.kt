package com.novelrealm.mobile.feature.reader.chapter

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterListChange
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.chapter.PositionRepository
import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.settings.BasePreferences
import com.novelrealm.mobile.core.preference.settings.DownloadPreferences
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SETTLE_MILLIS = 2_000L
private val MIDDLE = ChapterPosition(1, 4_000)

/** The reader records a reading at Mihon's cadence, and records nothing incognito. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ReaderViewModelProgressTest {

    @get:Rule val main = MainDispatcherRule()

    private val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })

    private lateinit var bed: ReaderTestbed
    private lateinit var novel: Novel
    private lateinit var chapters: List<Chapter>

    private val positions get() = PositionRepository(bed.database.handler)
    private val rows get() = ChapterRepository(bed.database.handler)

    private suspend fun TestScope.seed(count: Int = 3) {
        bed = ReaderTestbed.open(this, main.dispatcher)
        novel = bed.database.novel()
        // In the reader's order: the site lists the newest first.
        chapters = bed.database.chapters(novel.id, count).sortedByDescending { it.sourceOrder }
    }

    private fun open(chapter: Chapter) = bed.viewModel(chapter.id, session)

    @Test
    fun thePositionIsWrittenTwoSecondsAfterThePageSettles() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])

        viewModel.onAction(ReaderAction.Read(chapters[0].id, ChapterPosition(0, 9_000), 10))
        advanceTimeBy(SETTLE_MILLIS / 2)
        viewModel.onAction(ReaderAction.Read(chapters[0].id, MIDDLE, 40))
        advanceTimeBy(SETTLE_MILLIS - 1)

        assertNull(positions.getPosition(chapters[0].id))

        advanceTimeBy(2)

        assertEquals(MIDDLE, positions.getPosition(chapters[0].id))
        assertFalse(rows.getChapterById(chapters[0].id)!!.read)
    }

    @Test
    fun theEndOfTheTextFinishesTheChapterAtOnceAndOnlyItSetsTheTimeFinished() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])

        viewModel.onAction(ReaderAction.Read(chapters[0].id, MIDDLE, 99))
        advanceTimeBy(SETTLE_MILLIS + 1)

        assertNull(rows.getChapterById(chapters[0].id)!!.finishedAt)

        viewModel.onAction(ReaderAction.Read(chapters[0].id, ChapterPosition(1, 9_999), 100))

        val finished = rows.getChapterById(chapters[0].id)!!

        assertTrue(finished.read)
        assertNotNull(finished.finishedAt)
        assertTrue(viewModel.uiState.value.isRead)
        assertEquals(ChapterPosition(1, 9_999), positions.getPosition(chapters[0].id))
    }

    @Test
    fun aPauseWritesThePositionWaitingAndAddsTheTimeReadToTheHistory() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])

        viewModel.onAction(ReaderAction.Resumed)
        viewModel.onAction(ReaderAction.Read(chapters[0].id, MIDDLE, 40))
        viewModel.onAction(ReaderAction.Paused)

        val history = HistoryRepository(bed.database.handler).getHistoryByNovelId(novel.id)

        assertEquals(MIDDLE, positions.getPosition(chapters[0].id))
        assertEquals(listOf(chapters[0].id), history.map { it.chapterId })
        assertNotNull(history.single().readAt)
    }

    @Test
    fun aChangeOfChapterAddsTheTimeReadToTheChapterLeft() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])

        viewModel.onAction(ReaderAction.Resumed)
        viewModel.onAction(ReaderAction.OpenNext)

        val history = HistoryRepository(bed.database.handler).getHistoryByNovelId(novel.id)

        assertEquals(listOf(chapters[0].id), history.map { it.chapterId })
    }

    @Test
    fun enablingPrivateReadingDiscardsAPositionStillWaitingToBeSaved() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])

        viewModel.onAction(ReaderAction.Read(chapters[0].id, MIDDLE, 40))
        BasePreferences(bed.preferences).incognitoMode.set(true)
        viewModel.onAction(ReaderAction.Paused)
        advanceTimeBy(SETTLE_MILLIS + 1)

        assertNull(positions.getPosition(chapters[0].id))
    }

    @Test
    fun incognitoTheReaderRecordsNoPositionNoFinishAndNoHistory() = runTest(main.dispatcher) {
        seed()
        BasePreferences(bed.preferences).incognitoMode.set(true)

        val viewModel = open(chapters[0])

        viewModel.onAction(ReaderAction.Resumed)
        viewModel.onAction(ReaderAction.Read(chapters[0].id, MIDDLE, 40))
        advanceTimeBy(SETTLE_MILLIS + 1)
        viewModel.onAction(ReaderAction.Read(chapters[0].id, ChapterPosition(1, 9_999), 100))
        viewModel.onAction(ReaderAction.Paused)

        assertNull(positions.getPosition(chapters[0].id))
        assertFalse(rows.getChapterById(chapters[0].id)!!.read)
        assertEquals(emptyList<Long>(), HistoryRepository(bed.database.handler).getHistoryByNovelId(novel.id))
    }

    @Test
    fun aPositionFromAnotherDeviceMovesThePageOnlyUntilTheMemberMovesIt() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])

        positions.setPosition(chapters[0].id, MIDDLE)

        assertEquals(MIDDLE, viewModel.uiState.value.pulled?.position)

        // The page reads back the position it was moved to: that is not the member moving it.
        viewModel.onAction(ReaderAction.Read(chapters[0].id, MIDDLE, 40))
        positions.setPosition(chapters[0].id, ChapterPosition(1, 6_000))

        assertEquals(ChapterPosition(1, 6_000), viewModel.uiState.value.pulled?.position)

        viewModel.onAction(ReaderAction.Read(chapters[0].id, ChapterPosition(0, 2_000), 5))
        positions.setPosition(chapters[0].id, ChapterPosition(1, 8_000))

        assertEquals(ChapterPosition(1, 6_000), viewModel.uiState.value.pulled?.position)
    }

    @Test
    fun aPageMovedToAPositionPulledIsNotMovedThereAgainWhenItIsBuiltAgain() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])
        positions.setPosition(chapters[0].id, MIDDLE)

        val first = requireNotNull(viewModel.uiState.value.pulled)
        positions.setPosition(chapters[0].id, ChapterPosition(1, 6_000))
        viewModel.onAction(ReaderAction.PulledShown(first.id))

        val second = requireNotNull(viewModel.uiState.value.pulled)
        viewModel.onAction(ReaderAction.PulledShown(second.id))

        assertEquals(ChapterPosition(1, 6_000), second.position)
        assertNull(viewModel.uiState.value.pulled)
    }

    @Test
    fun aChapterOpensWhereItWasLeftAndAChapterReadFromItsStart() = runTest(main.dispatcher) {
        seed()
        positions.setPosition(chapters[0].id, MIDDLE)
        positions.setPosition(chapters[1].id, MIDDLE)
        rows.update(ChapterUpdate(chapters[1].id) { read = true })

        assertEquals(MIDDLE, open(chapters[0]).uiState.value.opening)
        assertEquals(ChapterPosition.START, open(chapters[1]).uiState.value.opening)
    }

    @Test
    fun finishingMarksTheUnreadChaptersOfTheSameNumberReadWhenAsked() = runTest(main.dispatcher) {
        seed()
        LibraryPreferences(bed.preferences).markDuplicateReadChapterAsRead
            .set(setOf(LibraryPreferences.MARK_DUPLICATE_CHAPTER_READ_EXISTING))
        val duplicate = ChapterListRepository(bed.database.handler).updateFromRemote(ChapterListChange(
            added = listOf(networkChapter(novel.id, 0).copy(url = "/again", chapterNumber = chapters[0].chapterNumber)),
        )).single()

        open(chapters[0]).onAction(ReaderAction.Read(chapters[0].id, ChapterPosition(1, 9_999), 100))

        assertTrue(rows.getChapterById(duplicate.id)!!.read)
        assertFalse(rows.getChapterById(chapters[1].id)!!.read)
    }

    @Test
    fun aDownloadedChapterDownloadsAheadPastAQuarterAndADeletionFollowsItsFinish() = runTest(main.dispatcher) {
        seed(count = 4)
        DownloadPreferences(bed.preferences).autoDownloadWhileReading.set(2)
        DownloadPreferences(bed.preferences).removeAfterReadSlots.set(0)
        bed.download(novel.url, chapters[0].url, "One.")
        bed.download(novel.url, chapters[1].url, "Two.")

        val viewModel = open(chapters[0])

        viewModel.onAction(ReaderAction.Read(chapters[0].id, ChapterPosition(0, 1_000), 20))

        assertEquals(emptyList<String>(), bed.downloads.aheadFrom)

        viewModel.onAction(ReaderAction.Read(chapters[0].id, ChapterPosition(0, 5_000), 30))

        assertEquals(listOf(chapters[1].url), bed.downloads.aheadFrom)

        viewModel.onAction(ReaderAction.Read(chapters[0].id, ChapterPosition(0, 9_999), 100))

        assertEquals(listOf(chapters[0].url), bed.downloads.finished)
    }

    @Test
    fun eachDownloadedChapterReadInARowDownloadsAheadAsTheMemberReadsOn() = runTest(main.dispatcher) {
        seed(count = 4)
        DownloadPreferences(bed.preferences).autoDownloadWhileReading.set(2)
        chapters.take(2).forEach { bed.download(novel.url, it.url, "One.\nTwo.") }

        val viewModel = open(chapters[0])

        viewModel.onAction(ReaderAction.Read(chapters[0].id, ChapterPosition(0, 5_000), 30))
        advanceUntilIdle()
        viewModel.onAction(ReaderAction.OpenNext)
        viewModel.onAction(ReaderAction.Read(chapters[1].id, ChapterPosition(0, 5_000), 30))
        viewModel.onAction(ReaderAction.Read(chapters[1].id, ChapterPosition(1, 0), 60))
        advanceUntilIdle()

        // Asked again past the quarter: the next chapter may have been downloading still the first time.
        assertEquals(listOf(chapters[1].url, chapters[2].url, chapters[2].url), bed.downloads.aheadFrom)
    }

    @Test
    fun aChapterShownKeepsItsNumberOfParagraphsForItsRow() = runTest(main.dispatcher) {
        seed()
        bed.download(novel.url, chapters[0].url, listOf("One.", "Two.", "Three.").joinToString("\n\n"))

        open(chapters[0])
        advanceUntilIdle()

        assertEquals(3L, rows.getChapterById(chapters[0].id)!!.blockCount)
    }

    @Test
    fun aQueuedChapterOpenedLeavesTheQueueAndComesBackFirstWhenTheReaderClosesBeforeItsEnd() =
        runTest(main.dispatcher) {
            seed()
            bed.downloads.queued += chapters[0].id

            val store = ViewModelStore()

            ViewModelProvider.create(store, viewModelFactory { initializer { open(chapters[0]) } })[
                ReaderViewModel::class]
            advanceUntilIdle()

            assertTrue(bed.downloads.queued.isEmpty())

            store.clear()
            advanceUntilIdle()

            assertEquals(listOf(chapters[0].id), bed.downloads.queuedFirst)
        }

    @Test
    fun aQueuedChapterReadThroughIsNotQueuedAgain() = runTest(main.dispatcher) {
        seed()
        DownloadPreferences(bed.preferences).removeAfterReadSlots.set(0)
        bed.downloads.queued += chapters[0].id

        val store = ViewModelStore()
        val viewModel = ViewModelProvider.create(store, viewModelFactory { initializer { open(chapters[0]) } })[
            ReaderViewModel::class]

        advanceUntilIdle()
        viewModel.onAction(ReaderAction.Read(chapters[0].id, ChapterPosition(0, 9_999), 100))
        store.clear()
        advanceUntilIdle()

        assertEquals(emptyList<Long>(), bed.downloads.queuedFirst)
    }

    @Test
    fun privateReadingNeverDownloadsAheadOrCleansUpAfterAnExplicitFinish() = runTest(main.dispatcher) {
        seed(count = 4)
        BasePreferences(bed.preferences).incognitoMode.set(true)
        DownloadPreferences(bed.preferences).autoDownloadWhileReading.set(2)
        DownloadPreferences(bed.preferences).removeAfterReadSlots.set(0)
        bed.download(novel.url, chapters[0].url, "One.")
        bed.download(novel.url, chapters[1].url, "Two.")

        val store = ViewModelStore()
        val factory = viewModelFactory { initializer { open(chapters[0]) } }
        val model = ViewModelProvider.create(store, factory)[ReaderViewModel::class]

        model.onAction(ReaderAction.Read(chapters[0].id, ChapterPosition(0, 5_000), 40))
        model.onAction(ReaderAction.Finish)
        store.clear()

        assertFalse(rows.getChapterById(chapters[0].id)!!.read)
        assertEquals(emptyList<String>(), bed.downloads.aheadFrom)
        assertEquals(emptyList<String>(), bed.downloads.finished)
        assertEquals(0, bed.downloads.pendingDeletions)
    }

    @Test
    fun theNextChapterIsPreparedPastAQuarterInPrivateReadingToo() = runTest(main.dispatcher) {
        seed()
        BasePreferences(bed.preferences).incognitoMode.set(true)

        val viewModel = open(chapters[0])

        viewModel.onAction(ReaderAction.Read(chapters[0].id, ChapterPosition(0, 5_000), 20))
        advanceUntilIdle()

        assertEquals(listOf(chapters[0].url), bed.source.read)

        viewModel.onAction(ReaderAction.Read(chapters[0].id, MIDDLE, 40))
        advanceUntilIdle()

        assertEquals(listOf(chapters[0].url, chapters[1].url), bed.source.read)
    }

    @Test
    fun closingTheReaderDeletesTheDownloadsKeptToDelete() = runTest(main.dispatcher) {
        seed()

        val store = ViewModelStore()
        val factory = viewModelFactory { initializer { open(chapters[0]) } }

        ViewModelProvider.create(store, factory)[ReaderViewModel::class]
        store.clear()

        assertEquals(1, bed.downloads.pendingDeletions)
    }
}
