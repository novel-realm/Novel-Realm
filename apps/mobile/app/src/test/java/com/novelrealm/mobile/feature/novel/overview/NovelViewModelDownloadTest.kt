package com.novelrealm.mobile.feature.novel.overview

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.chapter.ChapterListChange
import com.novelrealm.mobile.core.data.chaptersync.FLOW_START
import com.novelrealm.mobile.core.data.download.TEST_SOURCE_ID
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.database.FAVORITE_TIME
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.preference.library.LibraryPreferences.ChapterSwipe
import com.novelrealm.mobile.core.ui.download.ChapterDownloadTap
import com.novelrealm.mobile.core.ui.download.DownloadAmount
import com.novelrealm.mobile.feature.novel.chapters.ChapterListItem
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
internal class NovelViewModelDownloadTest : NovelViewModelTestBase() {
    @Test
    fun aSwipeAndASelectionQueueTheirChaptersInTheDownloads() = runTest {
        val page = fixture()
        val novel = page.harness.listedBefore(page.harness.fixture.novel(sourceId = TEST_SOURCE_ID))
        val chapters = page.harness.fixture.chapters(novel.id, 3)
        val model = page.viewModel(novel.id)

        page.downloads.source.answer = { awaitCancellation() }
        watch(model)
        advanceUntilIdle()
        model.onAction(NovelAction.Swipe(chapters[0], ChapterSwipe.Download))
        advanceUntilIdle()
        model.onAction(NovelAction.SelectAll(true))
        model.onAction(NovelAction.DownloadSelected)
        advanceUntilIdle()

        val queued = page.downloads.manager.queueState.value.map { it.chapter.id }

        assertEquals(chapters[0].id, queued.first())
        assertEquals(chapters.map { it.id }.toSet(), queued.toSet())
        assertEquals(chapters.map { it.id }.toSet(), model.uiState.value.list.downloadStates.keys)
        assertTrue(model.uiState.value.selection.isEmpty())
        assertTrue(model.uiState.value.notices.isEmpty())
    }

    @Test
    fun theFirstDownloadOutsideTheLibraryOffersToAddTheNovelOnlyOnce() = runTest {
        val page = fixture()
        val row = page.harness.fixture.novel(sourceId = TEST_SOURCE_ID, favorite = false)
        val novel = page.harness.listedBefore(row)
        val chapters = page.harness.fixture.chapters(novel.id, 2)
        val model = page.viewModel(novel.id)

        page.downloads.source.answer = { awaitCancellation() }
        watch(model)
        advanceUntilIdle()
        model.onAction(NovelAction.Swipe(chapters.first(), ChapterSwipe.Download))
        advanceUntilIdle()
        model.onAction(NovelAction.DownloadNext(DownloadAmount.CUSTOM, custom = 1))
        advanceUntilIdle()

        val offer = model.uiState.value.notices.single()
        assertEquals(UiText.Resource(R.string.novel_add_to_library_message), offer.message)
        assertEquals(UiText.Resource(R.string.novel_add_to_library_label), offer.actionLabel)
        assertTrue(offer.withDismissAction && offer.indefinite)

        model.onAction(NovelAction.NoticeDone(offer.id, NrNoticeResult.Performed))
        advanceUntilIdle()

        assertTrue(page.harness.novels.getNovelById(novel.id).favorite)
        assertTrue(model.uiState.value.notices.isEmpty())
    }

    @Test
    fun savingTheChapterDefaultsShowsAConfirmationButResettingDoesNot() = runTest {
        val page = fixture()
        val novel = page.harness.listedBefore(page.harness.fixture.novel())
        val model = page.viewModel(novel.id)

        watch(model)
        advanceUntilIdle()
        model.onAction(NovelAction.SetChapterDefaults(applyToLibrary = true))
        advanceUntilIdle()

        val notice = model.uiState.value.notices.single()
        assertEquals(UiText.Resource(R.string.novel_chapter_settings_updated_message), notice.message)
        assertFalse(notice.withDismissAction)

        model.onAction(NovelAction.NoticeDone(notice.id, NrNoticeResult.Dismissed))
        model.onAction(NovelAction.ResetChapterSettings)
        advanceUntilIdle()

        assertTrue(model.uiState.value.notices.isEmpty())
    }

    @Test
    fun theRowsShowTheirDownloadsAndTheDownloadedOnlyModeKeepsThem() = runTest {
        val page = fixture()
        val novel = page.harness.listedBefore(page.harness.fixture.novel(sourceId = TEST_SOURCE_ID))
        val chapters = page.harness.fixture.chapters(novel.id, 3)

        page.downloads.writeOnDisk(novel, chapters[1])
        page.downloads.cache.invalidateCache()

        val model = page.viewModel(novel.id)

        watch(model)
        advanceUntilIdle()

        val states = model.uiState.value.list.items.filterIsInstance<ChapterListItem.Item>()
            .associate { it.chapter.id to it.downloadState }

        assertEquals(mapOf(chapters[0].id to null, chapters[1].id to Download.State.DOWNLOADED,
            chapters[2].id to null), states)

        page.downloadedOnly.value = true
        advanceUntilIdle()

        assertEquals(listOf(chapters[1].id), model.uiState.value.list.chapters.map { it.id })
        assertTrue(model.uiState.value.list.filtered)
    }

    @Test
    fun aDownloadedChapterTheSiteRemovedKeepsItsPlaceUntilItsDownloadGoes() = runTest {
        val page = fixture()
        val novel = page.harness.listedBefore(page.harness.fixture.novel(sourceId = TEST_SOURCE_ID))
        // In the page's order: the newest first
        val chapters = page.harness.fixture.chapters(novel.id, 4).sortedBy { it.sourceOrder }

        page.downloads.writeOnDisk(novel, chapters[3])
        page.downloads.cache.invalidateCache()
        // The last two left the list of the site, and only the older one is downloaded
        page.harness.chapterList.updateFromRemote(
            ChapterListChange(removedIds = listOf(chapters[2].id, chapters[3].id), removedAt = FLOW_START))

        val model = page.viewModel(novel.id)

        watch(model)
        advanceUntilIdle()

        val list = model.uiState.value.list

        assertEquals(listOf(chapters[0].id, chapters[1].id, chapters[3].id), list.chapters.map { it.id })
        assertEquals(chapters[1].id, list.next?.id)

        model.onAction(NovelAction.DownloadChapter(list.chapters.last(), ChapterDownloadTap.DELETE))
        advanceUntilIdle()
        // The downloads tell their changes in the background scope, which advanceUntilIdle leaves alone
        runCurrent()
        advanceUntilIdle()

        assertEquals(listOf(chapters[0].id, chapters[1].id), model.uiState.value.list.chapters.map { it.id })
    }

    @Test
    fun aDownloadMadeWhileThePageIsHiddenShowsOnItsReturn() = runTest {
        val page = fixture()
        val novel = page.harness.listedBefore(page.harness.fixture.novel(sourceId = TEST_SOURCE_ID))
        val chapters = page.harness.fixture.chapters(novel.id, 3)
        val model = page.viewModel(novel.id)

        // The page opens, then is left long enough for its gate to shut
        advanceUntilIdle()
        page.downloads.writeOnDisk(novel, chapters[1])
        page.downloads.cache.invalidateCache()
        // The downloads run in the background scope, which advanceUntilIdle leaves alone
        runCurrent()

        val lists = watch(model)

        advanceUntilIdle()

        val states = lists.last().items.filterIsInstance<ChapterListItem.Item>()
            .associate { it.chapter.id to it.downloadState }

        assertEquals(mapOf(chapters[0].id to null, chapters[1].id to Download.State.DOWNLOADED,
            chapters[2].id to null), states)
    }

    @Test
    fun theMenuOfTheBarDownloadsTheNextUnreadChaptersInReadingOrder() = runTest {
        val page = fixture()
        val novel = page.harness.listedBefore(page.harness.fixture.novel(sourceId = TEST_SOURCE_ID))
        // In reading order: the site lists the newest first.
        val chapters = page.harness.fixture.chapters(novel.id, 4).sortedByDescending { it.sourceOrder }
        val model = page.viewModel(novel.id)

        page.downloads.source.answer = { awaitCancellation() }
        page.harness.chapters.setRead(listOf(chapters[0].id), read = true)
        watch(model)
        advanceUntilIdle()
        model.onAction(NovelAction.DownloadNext(DownloadAmount.CUSTOM, custom = 2))
        advanceUntilIdle()

        assertEquals(listOf(chapters[1].id, chapters[2].id),
            page.downloads.manager.queueState.value.map { it.chapter.id })
    }

    @Test
    fun aNovelLeavingTheLibraryLosesItsCoverAndItsDownloadsWhenTheMemberSaysSo() = runTest {
        val page = fixture()
        val novels = page.harness.novels
        val stored = novels.insertNetworkNovel(listOf(networkNovel(sourceId = TEST_SOURCE_ID)
            .copy(thumbnailUrl = "https://example.org/cover.jpg"))).single()

        novels.update(NovelUpdate(stored.id) { favoriteAt = FAVORITE_TIME })

        val novel = page.harness.listedBefore(novels.getNovelById(stored.id))
        val chapters = page.harness.fixture.chapters(novel.id, 2)
        val cover = checkNotNull(page.covers.getCoverFile(novel.thumbnailUrl)).apply {
            parentFile?.mkdirs()
            writeText("cover")
        }

        val file = page.downloads.writeOnDisk(novel, chapters[0])

        page.downloads.cache.invalidateCache()

        val model = page.viewModel(novel.id)

        watch(model)
        advanceUntilIdle()
        model.onAction(NovelAction.Favorite)
        advanceUntilIdle()

        assertEquals(NovelDialog.Remove(hasDownloads = true), model.uiState.value.dialog)
        assertTrue(cover.exists())
        assertTrue(file.exists())

        model.onAction(NovelAction.ConfirmRemoval(deleteDownloads = true))
        advanceUntilIdle()

        assertTrue(model.uiState.value.notices.isEmpty())
        assertFalse(cover.exists())
        assertFalse(file.exists())
    }
}
