package com.novelrealm.mobile.core.sitenetwork.checks

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingSource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.app.navigation.book.route
import com.novelrealm.mobile.core.data.catalog.chapterRefResponse
import com.novelrealm.mobile.core.data.catalog.novelRefResponse
import com.novelrealm.mobile.core.data.inbox.notificationDestination
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.source.browse.SourceListing
import com.novelrealm.mobile.core.data.source.browse.SourcePagingSource
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.sitenetwork.sites.BrowserCheckException
import com.novelrealm.mobile.core.ui.siteerror.siteErrorText
import com.novelrealm.mobile.feature.explore.globalsearch.GlobalSearchNavigation
import com.novelrealm.mobile.feature.explore.globalsearch.GlobalSearchScreen
import com.novelrealm.mobile.feature.explore.globalsearch.GlobalSearchViewModel
import com.novelrealm.mobile.feature.explore.sourcesearch.SearchItemResult
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderViewModel
import com.novelrealm.mobile.feature.webview.check.SiteCheckScreen
import com.novelrealm.mobile.feature.webview.check.SiteCheckViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteChecksJourneysTest : SiteCheckTestbed(Dispatchers.Unconfined) {
    private suspend fun global() = withContext(Dispatchers.Main) {
        GlobalSearchViewModel(app.globalSearchRepository, SavedStateHandle(mapOf("query" to TITLE)))
            .also { models += it }
    }

    private suspend fun GlobalSearchViewModel.results() =
        uiState.first { it.total == sites.size && it.progress == it.total }.items

    /** This is the paging source opened by a tap on a source name, with the query of its row. */
    private suspend fun browse(id: Long = first.id, query: String = TITLE): Novel {
        val source = checkNotNull(app.sourceBrowseRepository.source(id))
        val paging = SourcePagingSource(source, SourceListing.Search(query, FilterList()),
            app.interactors.networkToLocalNovel, Dispatchers.IO)
        val page = paging.load(PagingSource.LoadParams.Refresh(null, 25, false))

        return (page as PagingSource.LoadResult.Page).data.single()
    }

    private suspend fun tap(model: GlobalSearchViewModel): Pair<Long, String> {
        val opened = CompletableDeferred<Pair<Long, String>>()
        val navigation = GlobalSearchNavigation({}, {}, { id, query -> opened.complete(id to query) })

        compose.setContent {
            NovelRealmTheme { GlobalSearchScreen(navigation, viewModel = model) }
        }

        compose.onNodeWithText(first.name).performClick()

        return opened.await()
    }

    @Test
    fun threeCheckedSitesShowTheirErrorsAndTheOtherSiteStillAnswers() = journey(4) {
        sites.last().allowed.add(SEARCH)

        val model = global()
        val results = model.results()
        val success = results.first().result as SearchItemResult.Success

        assertEquals(TITLE, success.novels.single().value.title)
        assertEquals(sites.take(3).map { it.id }.toSet(), results.drop(1).map { it.source.id }.toSet())
        results.drop(1).forEach {
            val error = (it.result as SearchItemResult.Error).error

            assertTrue(error is BrowserCheckException)
            assertEquals(UiText.Resource(R.string.error_site_cloudflare_message), siteErrorText(error))
        }

        assertEquals(List(3) { listOf(SEARCH) }, sites.take(3).map { it.browserVisits.toList() })
        assertTrue(prompts.isEmpty())

        compose.setContent {
            NovelRealmTheme {
                GlobalSearchScreen(GlobalSearchNavigation({}, {}, { _, _ -> }), viewModel = model)
            }
        }

        compose.onAllNodesWithText(compose.activity.getString(R.string.error_site_cloudflare_message))
            .assertCountEquals(3)
    }

    @Test
    fun leavingDuringHiddenChecksNeverQueuesAPage() = journey(2) {
        sites.forEach { it.holdBrowser() }

        val model = global()

        while (sites.any { it.browserVisits.isEmpty() }) delay(10)
        model.viewModelScope.coroutineContext[Job]?.cancelAndJoin()

        // Wait for the shared attempts to finish even though the search has gone away.
        val finishing = sites.map { site ->
            async(Unattended, start = CoroutineStart.UNDISPATCHED) {
                app.siteChecks.Attempt().pass(SiteCheck((site.address + SEARCH).toHttpUrl(), null))
            }
        }

        sites.forEach { it.releaseBrowser() }

        assertTrue(finishing.awaitAll().none { it })
        assertEquals(List(2) { listOf(SEARCH) }, sites.map { it.browserVisits.toList() })
        assertTrue(prompts.isEmpty())
        assertNull(app.memberCheckStore.shown.value)
    }

    @Test
    fun tappingTheFailedSourceImmediatelyCanAskAndResumeTheSameSearch() = journey {
        val model = global()

        assertTrue(model.results().single().result is SearchItemResult.Error)
        assertTrue(prompts.isEmpty())

        val (id, query) = tap(model)
        val result = async { browse(id, query) }

        pass(SEARCH)

        assertEquals(TITLE, result.await().title)
        assertEquals(listOf(SEARCH), prompts)
    }

    @Test
    fun tappingTheSourceDuringItsHiddenCheckSharesItAndCanStillAsk() = journey {
        first.holdBrowser()

        val model = global()

        while (first.browserVisits.isEmpty()) delay(10)

        val (id, query) = tap(model)
        val result = async { browse(id, query) }

        while (first.requests.size < 2) delay(10)
        first.releaseBrowser()
        pass(SEARCH)

        assertEquals(TITLE, result.await().title)
        assertEquals(listOf(SEARCH), first.browserVisits)
        assertEquals(listOf(SEARCH), prompts)
        assertTrue(model.results().single().result is SearchItemResult.Error)
    }

    private suspend fun openNotification(): ReaderViewModel {
        val notice = inboxNotice("reply").copy(
            novelRef = novelRefResponse(7, TITLE).copy(source = first.key, address = BOOK),
            chapterRef = chapterRefResponse(70, 1, "One").copy(address = CHAPTER),
        )

        val book = checkNotNull(notificationDestination(notice))
        val route = checkNotNull(app.communityBooks.opener.open(book)).route() as ReaderRoute
        val chapter = checkNotNull(app.interactors.getChapter.await(route.chapterId))

        assertTrue(chapter.provisional)
        assertNull(checkNotNull(app.interactors.getNovel.await(chapter.novelId)).chapterListCompleteAt)

        val saved = SavedStateHandle(mapOf("chapterId" to route.chapterId, "commentId" to route.commentId))

        return withContext(Dispatchers.Main) {
            ReaderViewModel(saved, app.reader.readerRepository, app.reader.progressRepository, app.readerPreferences,
                app.sessionStore, app.anchorRepository).also { models += it }
        }
    }

    @Test
    fun aChapterFromANotificationCanAskForItsTextButNeverForTheRestOfTheList() = journey {
        val reader = openNotification()

        app.memberCheckStore.shown.filterNotNull().first()
        first.holdBrowser()
        pass(CHAPTER)

        while (BOOK !in first.browserVisits) delay(10)

        val visible = reader.uiState.first { it.chapter != null && it.viewer?.listPending == true }

        assertEquals(TITLE, visible.chapter?.content)
        first.releaseBrowser()

        val completed = reader.uiState.first { it.viewer?.listPending == false }

        assertEquals(visible.chapter, completed.chapter)
        assertNull(completed.failure)
        assertTrue(completed.notices.isEmpty())
        assertEquals(listOf(CHAPTER, BOOK), first.browserVisits)
        assertEquals(listOf(CHAPTER), prompts)
    }

    @Test
    fun aSingleSiteStillTriesTheBrowserAsksOnceAndReplays() = journey {
        val viewModel = withContext(Dispatchers.Main) {
            SiteCheckViewModel(app.memberCheckStore, app.siteBrowsingStore).also { models += it }
        }

        val title = compose.activity.getString(R.string.webview_site_check_title, first.host)

        compose.setContent {
            NovelRealmTheme { SiteCheckScreen(viewModel = viewModel) }
        }

        compose.onNodeWithText(title).assertDoesNotExist()

        val result = async { browse() }

        viewModel.uiState.first { it.page != null }
        compose.onNodeWithText(title).assertIsDisplayed()

        // The controlled page now grants access. Let the visible WebView read it and close the dialog itself.
        first.allowed.add(SEARCH)
        compose.waitUntil(SCREEN_TIMEOUT_MILLIS) { viewModel.uiState.value.page == null }
        compose.onNodeWithText(title).assertDoesNotExist()

        assertEquals(TITLE, result.await().title)
        assertEquals(listOf(SEARCH, SEARCH), first.requests)
        assertEquals(listOf(SEARCH, SEARCH), first.browserVisits)
        assertEquals(listOf(SEARCH), prompts)
        assertNull(app.memberCheckStore.shown.value)
    }
}
