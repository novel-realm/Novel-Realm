package com.novelrealm.mobile.feature.novel.overview

import com.novelrealm.mobile.core.data.novelsource.NovelSite
import com.novelrealm.mobile.core.data.source.PagedSource
import com.novelrealm.mobile.core.data.source.siteChapters
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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
}
