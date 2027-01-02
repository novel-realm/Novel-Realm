package com.novelrealm.mobile.feature.novel.overview

import com.novelrealm.mobile.core.data.novelsource.NovelSite
import com.novelrealm.mobile.core.data.source.PagedSource
import com.novelrealm.mobile.core.data.source.http.HttpException
import com.novelrealm.mobile.core.data.source.siteChapters
import com.novelrealm.mobile.core.data.sourcedb.StoredSource
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.feature.novel.chapters.NovelChapterList
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The site's list of a novel, which its page and the reader opened from it both ask for. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
internal class NovelViewModelListingTest : NovelViewModelTestBase() {

    @Test
    fun aReaderOpenedWhileThePageListsTheSiteWaitsForThatListInsteadOfAskingAgain() = runTest {
        var lists = 0
        val source = PagedCatalogue(PagedSource(siteChapters(1..6).chunked(3)).apply {
            pageMillis = 100
            beforePage = { index -> if (index == 0) lists++ }
        })

        val page = fixture { it.copy(source = source) }
        val novel = page.harness.fixture.novel()
        val read = page.harness.fixture.chapters(novel.id, 3).first()

        watch(page.viewModel(novel.id))
        runCurrent()
        page.refresh.completeList(novel, NovelSite(null, source), read.id)

        assertEquals(1, lists)
        assertEquals(6, page.harness.rows(novel.id).size)
    }

    @Test
    fun aTryAgainAfterTheSiteFailedEverythingBringsTheDetailsWithTheList() = runTest {
        var down = true
        val failsWhenDown = { if (down) throw HttpException(503, "https://site.test/novel") }
        val source = PagedSource(listOf(siteChapters(1..2))).apply { beforePage = { failsWhenDown() } }

        val site = DetailsOf(PagedCatalogue(source)) {
            failsWhenDown()
            it.copy(author = "Ray Baker")
        }

        val page = fixture { it.copy(source = site) }
        val model = page.viewModel(page.harness.fixture.novel().id)

        watch(model)
        advanceUntilIdle()
        down = false
        model.onAction(NovelAction.Retry)
        advanceUntilIdle()

        assertEquals("Ray Baker" to 2, model.uiState.value.let { it.novel?.author to it.list.chapters.size })
    }

    @Test
    fun aNovelOutsideTheLibraryStartsAtItsFirstChapterOnceTheSiteListedThemAll() = runTest {
        val page = fixture { it.copy(source = PagedCatalogue(slowSite())) }
        val lists = watch(page.viewModel(page.harness.fixture.novel(favorite = false).id))

        advanceUntilIdle()

        assertTrue(lists.any { it.chapters.size == 2 })
        assertEquals(listOf(6 to 1.0), lists.starts())
    }

    @Test
    fun aNovelAddedToTheLibraryWhileTheSiteListsItStillWaitsForItsFirstChapter() = runTest {
        val site = slowSite()
        val page = fixture { it.copy(source = PagedCatalogue(site)) }
        val model = page.viewModel(page.harness.fixture.novel(favorite = false).id)

        site.beforePage = { index -> if (index == 1) model.onAction(NovelAction.Favorite) }

        val lists = watch(model)

        advanceUntilIdle()

        assertTrue(checkNotNull(model.uiState.value.novel).favorite)
        assertEquals(listOf(6 to 1.0), lists.starts())
    }

    @Test
    fun aNovelOfTheLibraryStartsBeforeTheSiteListedItsChapters() = runTest {
        val page = fixture { it.copy(source = PagedCatalogue(slowSite())) }
        val novel = page.harness.fixture.novel()

        page.harness.fixture.chapters(novel.id, 3)

        val lists = watch(page.viewModel(novel.id))

        advanceUntilIdle()

        assertEquals(3, lists.first { it.next != null }.chapters.size)
    }

    @Test
    fun aPageOpenWithoutItsExtensionReadsTheSiteOnceItIsInstalledAndSaysWhenItIsRemoved() = runTest {
        val missing = StoredSource(2, "lnreader:alpha", "lnreader:alpha", "Alpha", "en", installed = false)
        val page = fixture { it.copy(stored = missing) }
        val model = page.viewModel(page.harness.fixture.novel().id)
        val lists = watch(model)

        advanceUntilIdle()

        val before = checkNotNull(model.uiState.value.site)

        page.site.value = NovelSite(missing.copy(installed = true), PagedCatalogue(slowSite()))
        advanceUntilIdle()

        val installed = checkNotNull(model.uiState.value.site)

        page.site.value = NovelSite(missing, null)
        advanceUntilIdle()

        assertEquals(listOf(true, false, true),
            listOf(before, installed, model.uiState.value.site).map { it?.stub })
        assertEquals(6, lists.last().chapters.size)
    }

    /** Six chapters, the newest first, in pages slow enough that each is drawn before the next one comes. */
    private fun slowSite() = PagedSource(siteChapters(1..6).chunked(2)).apply { pageMillis = 1_000 }

    /** How many chapters each list that can be started shows, and the number of the one it starts with. */
    private fun List<NovelChapterList>.starts(): List<Pair<Int, Double>> =
        mapNotNull { list -> list.next?.let { list.chapters.size to it.chapterNumber } }.distinct()
}
