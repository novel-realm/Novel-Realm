package com.novelrealm.mobile.feature.reader.chapter

import app.cash.turbine.test
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.chapter.PositionRepository
import com.novelrealm.mobile.core.data.chaptercache.CachedChapter
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.preference.reader.ReaderPreferences
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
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

private const val UNKNOWN_CHAPTER = 99L
private const val LARGE_FONT_SIZE = 24
private val MIDDLE = ChapterPosition(1, 4_000)

/** The reader opens on its text first, from the nearest place that has it. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ReaderViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })

    private lateinit var bed: ReaderTestbed
    private lateinit var novel: Novel
    private lateinit var chapters: List<Chapter>

    private suspend fun TestScope.seed(count: Int = 3) {
        bed = ReaderTestbed.open(this, main.dispatcher)
        novel = bed.database.novel()
        // In the reader's order: the site lists the newest first.
        chapters = bed.database.chapters(novel.id, count).sortedByDescending { it.sourceOrder }
    }

    private val rows get() = ChapterRepository(bed.database.handler)

    private fun open(chapter: Chapter) = bed.viewModel(chapter.id, session)

    private suspend fun bookmarked(chapter: Chapter) = rows.getChapterById(chapter.id)!!.bookmark

    @Test
    fun aDownloadedChapterOpensOnItsFileWithoutAskingTheSiteOrTheCache() = runTest(main.dispatcher) {
        seed()
        bed.download(novel.url, chapters[1].url, "Downloaded.\nText.")
        bed.cache.putText(CachedChapter(READER_FAMILY, chapters[1].url), "Cached.")

        val state = open(chapters[1]).uiState.value

        assertEquals("Downloaded.\nText.", state.chapter?.content)
        assertEquals("en", state.language)
        assertEquals(emptyList<String>(), bed.source.read)
    }

    @Test
    fun aChapterReadOnlineOpensOnTheCacheBeforeTheSite() = runTest(main.dispatcher) {
        seed()
        bed.cache.putText(CachedChapter(READER_FAMILY, chapters[0].url), "Cached.")

        assertEquals("Cached.", open(chapters[0]).uiState.value.chapter?.content)
        assertEquals(emptyList<String>(), bed.source.read)
    }

    @Test
    fun aChapterNowhereOnThePhoneIsReadFromItsSiteOnceThenFromMemory() = runTest(main.dispatcher) {
        seed()

        val first = open(chapters[0]).uiState.value
        val again = open(chapters[0]).uiState.value

        assertEquals(siteText(chapters[0].url), first.chapter?.content)
        assertEquals(siteText(chapters[0].url), again.chapter?.content)
        assertEquals(listOf(chapters[0].url), bed.source.read)
        assertEquals(chapters[0].id to 0, bed.preparation.shaped.first())
    }

    @Test
    fun theChaptersOfTheNovelGiveTheNeighboursInReadingOrder() = runTest(main.dispatcher) {
        seed()

        val state = open(chapters[1]).uiState.value

        assertEquals(chapters[0].id, state.previousChapter?.id)
        assertEquals(chapters[2].id, state.nextChapter?.id)
        assertEquals(2, state.viewer?.rank)
        assertEquals(3, state.viewer?.count)
    }

    @Test
    fun theNextChapterOpensInPlaceOfTheOneRead() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])

        viewModel.onAction(ReaderAction.OpenNext)

        assertEquals(chapters[1].id, viewModel.uiState.value.chapter?.id)
        assertEquals(chapters[0].id, viewModel.uiState.value.previousChapter?.id)
    }

    @Test
    fun aFailureOfTheSiteSaysWhyAndARetryReadsTheChapterAgain() = runTest(main.dispatcher) {
        seed()
        bed.source.failure = IOException("unreachable")

        val viewModel = open(chapters[0])

        assertTrue(viewModel.uiState.value.failure?.offline == true)
        assertNull(viewModel.uiState.value.chapter)

        bed.source.failure = null
        viewModel.onAction(ReaderAction.Retry)

        assertEquals(siteText(chapters[0].url), viewModel.uiState.value.chapter?.content)
        assertNull(viewModel.uiState.value.failure)
    }

    @Test
    fun anOpenedChapterShowsItsTitleItsNovelAndItsBookmark() = runTest(main.dispatcher) {
        seed()
        rows.update(ChapterUpdate(chapters[1].id) { bookmark = true })

        val state = open(chapters[1]).uiState.value

        assertFalse(state.isLoading)
        assertNull(state.failure)
        assertEquals(chapters[1].name, state.chapter?.title)
        assertEquals(ReaderNovel(novel.id, novel.title, novel.author, novel.thumbnailUrl), state.novel)
        assertTrue(state.isBookmarked)
        assertFalse(state.isRead)
    }

    @Test
    fun aChapterAloneInItsNovelOpensWithoutNeighbours() = runTest(main.dispatcher) {
        seed(count = 1)

        val state = open(chapters[0]).uiState.value

        assertNull(state.previousChapter)
        assertNull(state.nextChapter)
        assertEquals(1, state.viewer?.rank)
        assertEquals(1, state.viewer?.count)
    }

    @Test
    fun aChapterAloneOnThePhoneFindsItsNeighboursOnceTheListOfItsNovelIsComplete() = runTest(main.dispatcher) {
        seed(count = 1)

        val asked = mutableListOf<Pair<Long, Long>>()

        bed.completeList = { partial, reading ->
            asked += partial.id to reading
            bed.database.chapters(partial.id, 3)
        }

        val viewModel = open(chapters[0])

        assertEquals(listOf(novel.id to chapters[0].id), asked)
        assertEquals(3, viewModel.uiState.value.viewer?.count)
        assertTrue(viewModel.uiState.value.hasNext || viewModel.uiState.value.hasPrevious)
    }

    @Test
    fun openingBeforeTheFirstChapterChangesNothing() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])
        val before = viewModel.uiState.value

        viewModel.onAction(ReaderAction.OpenPrevious)

        assertFalse(before.hasPrevious)
        assertEquals(before, viewModel.uiState.value)
        assertEquals(listOf(chapters[0].url), bed.source.read)
    }

    @Test
    fun aChapterNoLongerOnThePhoneSaysSoInsteadOfLoading() = runTest(main.dispatcher) {
        seed()

        val state = bed.viewModel(UNKNOWN_CHAPTER, session).uiState.value

        assertFalse(state.isLoading)
        assertNull(state.chapter)
        assertEquals(UiText.Resource(R.string.reader_phase_empty_title), state.failure?.message)
        assertEquals(emptyList<String>(), bed.source.read)
    }

    @Test
    fun theChapterReadStaysOnScreenWhileTheNextOneLoads() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])

        viewModel.uiState.test {
            assertEquals(chapters[0].id, awaitItem().chapter?.id)

            viewModel.onAction(ReaderAction.OpenNext)

            val loading = awaitItem()

            assertTrue(loading.loadingAdjacent)
            assertFalse(loading.isLoading)
            assertEquals(chapters[0].id, loading.chapter?.id)

            val loaded = awaitItem()

            assertEquals(chapters[1].id, loaded.chapter?.id)
            assertFalse(loaded.loadingAdjacent)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun aNeighbourThatFailsLeavesTheChapterReadOnScreenAndARetryOpensIt() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])

        bed.source.failure = IOException("unreachable")
        viewModel.onAction(ReaderAction.OpenNext)

        assertTrue(viewModel.uiState.value.failure?.offline == true)
        assertEquals(chapters[0].id, viewModel.uiState.value.chapter?.id)
        assertFalse(viewModel.uiState.value.loadingAdjacent)

        bed.source.failure = null
        viewModel.onAction(ReaderAction.Retry)

        assertEquals(chapters[1].id, viewModel.uiState.value.chapter?.id)
        assertNull(viewModel.uiState.value.failure)
        assertFalse(rows.getChapterById(chapters[0].id)!!.read)
    }

    @Test
    fun aRetryAfterANeighbourFailedKeepsTheChapterReadOnScreen() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])

        bed.source.failure = IOException("unreachable")
        viewModel.onAction(ReaderAction.OpenNext)
        bed.source.failure = null

        viewModel.uiState.test {
            assertNotNull(awaitItem().failure)

            viewModel.onAction(ReaderAction.Retry)

            val loading = awaitItem()

            assertTrue(loading.loadingAdjacent)
            assertFalse(loading.isLoading)
            assertEquals(chapters[0].id, loading.chapter?.id)
            assertNull(loading.failure)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun theFailureOfANeighbourLeavesOnceTheMemberReadsOn() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])

        bed.source.failure = IOException("unreachable")
        viewModel.onAction(ReaderAction.OpenNext)
        viewModel.onAction(ReaderAction.Read(chapters[0].id, MIDDLE, 20))

        assertNull(viewModel.uiState.value.failure)

        viewModel.onAction(ReaderAction.OpenNext)
        viewModel.onAction(ReaderAction.DismissFailure)

        assertNull(viewModel.uiState.value.failure)
        assertEquals(chapters[0].id, viewModel.uiState.value.chapter?.id)
    }

    @Test
    fun theBookmarkTogglesOnThenOffOnTheChaptersRow() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])

        viewModel.onAction(ReaderAction.ToggleFavorite)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isBookmarked)
        assertTrue(bookmarked(chapters[0]))

        viewModel.onAction(ReaderAction.ToggleFavorite)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isBookmarked)
        assertFalse(bookmarked(chapters[0]))
    }

    @Test
    fun eachChapterKeepsItsOwnBookmarkAcrossChangesOfChapter() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])

        viewModel.onAction(ReaderAction.ToggleFavorite)
        viewModel.onAction(ReaderAction.OpenNext)
        viewModel.onAction(ReaderAction.ToggleFavorite)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.notices.isEmpty())
        assertEquals(listOf(true, true, false), chapters.map { bookmarked(it) })

        viewModel.onAction(ReaderAction.OpenPrevious)

        assertTrue(viewModel.uiState.value.isBookmarked)

        viewModel.onAction(ReaderAction.ToggleFavorite)
        viewModel.onAction(ReaderAction.OpenNext)
        advanceUntilIdle()

        assertFalse(bookmarked(chapters[0]))
        assertTrue(viewModel.uiState.value.isBookmarked)
    }

    @Test
    fun aSecondBookmarkTapBeforeTheFirstIsWrittenHasTheLastWord() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])

        viewModel.onAction(ReaderAction.ToggleFavorite)
        viewModel.onAction(ReaderAction.ToggleFavorite)

        assertFalse(viewModel.uiState.value.isBookmarked)

        advanceUntilIdle()

        assertFalse(bookmarked(chapters[0]))
    }

    @Test
    fun aCommunityActionBeforeTheCommunityIsReadySaysWhyUntilDismissed() = runTest(main.dispatcher) {
        seed()

        val signedOut = open(chapters[0])

        signedOut.onAction(ReaderAction.CommunityPending)

        val notice = signedOut.uiState.value.notices.single()

        assertEquals(UiText.Resource(R.string.reader_community_off_notice), notice.message)

        signedOut.onAction(ReaderAction.DismissNotice(notice.id))

        assertTrue(signedOut.uiState.value.notices.isEmpty())

        session.onAuthenticated("token", "reader", 1L)

        val connecting = open(chapters[0])

        connecting.onAction(ReaderAction.CommunityPending)

        assertEquals(UiText.Resource(R.string.reader_community_connecting_notice),
            connecting.uiState.value.notices.single().message)
    }

    @Test
    fun finishingExplicitlyMarksTheChapterReadWithoutLeavingIt() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])

        viewModel.onAction(ReaderAction.Finish)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isRead)
        assertEquals(chapters[0].id, viewModel.uiState.value.chapter?.id)
        assertTrue(viewModel.uiState.value.notices.isEmpty())
        assertTrue(rows.getChapterById(chapters[0].id)!!.read)

        viewModel.onAction(ReaderAction.OpenNext)

        assertFalse(viewModel.uiState.value.isRead)

        viewModel.onAction(ReaderAction.OpenPrevious)

        assertTrue(viewModel.uiState.value.isRead)
    }

    @Test
    fun rereadingAChapterReadKeepsWhereTheReaderStoppedAndLeavesItRead() = runTest(main.dispatcher) {
        seed()
        rows.update(ChapterUpdate(chapters[0].id) { read = true })

        val viewModel = open(chapters[0])

        viewModel.onAction(ReaderAction.Read(chapters[0].id, MIDDLE, 40))
        viewModel.onAction(ReaderAction.Paused)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isRead)
        assertEquals(MIDDLE, PositionRepository(bed.database.handler).getPosition(chapters[0].id))
        assertTrue(rows.getChapterById(chapters[0].id)!!.read)
    }

    @Test
    fun pastAQuarterTheNextChapterIsReadAheadAndOpensFromMemory() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])

        viewModel.onAction(ReaderAction.Read(chapters[0].id, ChapterPosition(0, 1_000), 20))

        assertEquals(listOf(chapters[0].url), bed.source.read)

        viewModel.onAction(ReaderAction.Read(chapters[0].id, ChapterPosition(0, 5_000), 30))

        assertEquals(listOf(chapters[0].url, chapters[1].url), bed.source.read)
        assertTrue(chapters[1].id to 0 in bed.preparation.shaped)

        viewModel.onAction(ReaderAction.OpenNext)

        assertEquals(siteText(chapters[1].url), viewModel.uiState.value.chapter?.content)
        assertEquals(listOf(chapters[0].url, chapters[1].url), bed.source.read)
    }

    @Test
    fun aChangeOfTheReadingSettingsReachesTheStoreAndAResetRestoresTheDefaults() = runTest(main.dispatcher) {
        seed()

        val viewModel = open(chapters[0])
        val store = ReaderPreferences(bed.preferences)

        viewModel.onAction(ReaderAction.UpdatePreferences { it.copy(fontSize = LARGE_FONT_SIZE) })

        assertEquals(LARGE_FONT_SIZE, store.settings().fontSize)
        assertEquals(LARGE_FONT_SIZE, viewModel.uiState.value.preferences.fontSize)

        viewModel.onAction(ReaderAction.ResetPreferences)

        assertEquals(ReaderSettings.DEFAULT, store.settings())
        assertEquals(ReaderSettings.DEFAULT, viewModel.uiState.value.preferences)

        val reset = requireNotNull(viewModel.uiState.value.resetId)

        viewModel.onAction(ReaderAction.UndoReset(reset))

        assertNull(viewModel.uiState.value.resetId)
        assertEquals(LARGE_FONT_SIZE, viewModel.uiState.value.preferences.fontSize)
        assertEquals(LARGE_FONT_SIZE, store.settings().fontSize)
    }
}
