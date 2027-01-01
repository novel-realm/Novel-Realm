package com.novelrealm.mobile.feature.novel.overview

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.api.EditionChapterApi
import com.novelrealm.client.api.SheetApi
import com.novelrealm.client.model.EditionChapterResponse
import com.novelrealm.client.model.EditionChaptersRequest
import com.novelrealm.client.model.EditionChaptersResponse
import com.novelrealm.client.model.SheetLookupRequest
import com.novelrealm.client.model.SheetLookupResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.GetCategories
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.category.SetNovelCategories
import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.chaptermark.SetReadStatus
import com.novelrealm.mobile.core.data.chaptermark.UpdateChapter
import com.novelrealm.mobile.core.data.chaptersync.ChapterSyncHarness
import com.novelrealm.mobile.core.data.chaptersync.FLOW_START
import com.novelrealm.mobile.core.data.communitypick.AwaitNovelLink
import com.novelrealm.mobile.core.data.communitypick.CommunityPickRepository
import com.novelrealm.mobile.core.data.communitypick.linkNovel
import com.novelrealm.mobile.core.data.cover.CoverCache
import com.novelrealm.mobile.core.data.download.DownloadTestbed
import com.novelrealm.mobile.core.data.download.listing.ChapterDownloads
import com.novelrealm.mobile.core.data.library.favorite.GetDuplicateLibraryNovel
import com.novelrealm.mobile.core.data.library.favorite.LibraryFollowUps
import com.novelrealm.mobile.core.data.library.favorite.ToggleFavorite
import com.novelrealm.mobile.core.data.library.schedule.FetchInterval
import com.novelrealm.mobile.core.data.link.LinkJobRepository
import com.novelrealm.mobile.core.data.link.LinkRepository
import com.novelrealm.mobile.core.data.link.LinkRequests
import com.novelrealm.mobile.core.data.link.LinkSession
import com.novelrealm.mobile.core.data.link.NovelFigures
import com.novelrealm.mobile.core.data.novel.LibraryRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.novelchange.SetNovelChapterFlags
import com.novelrealm.mobile.core.data.novelchange.SetNovelDefaultChapterFlags
import com.novelrealm.mobile.core.data.novelchange.UpdateNovel
import com.novelrealm.mobile.core.data.novelchange.UpdateNovelFromRemote
import com.novelrealm.mobile.core.data.novelchange.UpdateNovelNotes
import com.novelrealm.mobile.core.data.novelpage.ChapterMarkRepository
import com.novelrealm.mobile.core.data.novelpage.NovelEditRepository
import com.novelrealm.mobile.core.data.novelpage.NovelInteractors
import com.novelrealm.mobile.core.data.novelpage.NovelPageRepository
import com.novelrealm.mobile.core.data.novelpage.NovelRefreshRepository
import com.novelrealm.mobile.core.data.novelpage.NovelServer
import com.novelrealm.mobile.core.data.novelsource.NovelSite
import com.novelrealm.mobile.core.data.serverlist.ServerChapterList
import com.novelrealm.mobile.core.data.serverlist.ServerLookup
import com.novelrealm.mobile.core.data.source.PagedSource
import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.catalogue.Source
import com.novelrealm.mobile.core.data.source.http.HttpException
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.novel.SNovelUpdate
import com.novelrealm.mobile.core.data.sourcedb.StoredSource
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.preference.chapter.ChapterSettings
import com.novelrealm.mobile.core.preference.library.LibraryPreferences.ChapterSwipe
import com.novelrealm.mobile.core.ui.opening.RoutePreparation
import com.novelrealm.mobile.feature.novel.chapters.ChapterListPhase
import com.novelrealm.mobile.feature.novel.chapters.NovelChapterList
import com.novelrealm.mobile.feature.novel.refresh.RefreshStatus
import com.novelrealm.mobile.feature.novel.reviews.ReviewsLink
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.unusedApi
import java.math.BigDecimal
import kotlin.coroutines.ContinuationInterceptor
import kotlin.io.path.createTempDirectory
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SERVER_NOVEL = 90L
private const val CHIKARI_CHAPTERS = 1_432
private const val MARKED_AT_ONCE = 100
private const val PAGE_MILLIS = 100L

/** A paged site as the catalogue of a source. */
internal class PagedCatalogue(private val paged: PagedSource) : CatalogueSource, Source by paged {
    override val lang: String get() = paged.lang
}

/** A [site] whose page of a novel gives what [read] makes of it, or fails as it does. */
internal class DetailsOf(private val site: CatalogueSource, private val read: (SNovel) -> SNovel) :
    CatalogueSource by site {
    override suspend fun getNovelUpdate(novel: SNovel, chapters: List<SChapter>, fetchDetails: Boolean,
        fetchChapters: Boolean): SNovelUpdate = SNovelUpdate(read(novel), emptyList())
}

/** The server's list of an edition: the chapters of [numbers], in one page. */
private class FakeEditions(private val numbers: IntRange) : EditionChapterApi {
    override suspend fun chaptersAfter(editionChaptersRequest: EditionChaptersRequest): List<EditionChaptersResponse> {
        val edition = editionChaptersRequest.editions.single().editionId
        val chapters = numbers.map {
            EditionChapterResponse("/chapter/$it", 500L + it, "Chapter $it", BigDecimal(it), it, null,
                FLOW_START.toString())
        }

        return listOf(EditionChaptersResponse(chapters, edition, more = false))
    }
}

/** The repositories of the novel page on a database in memory, the site [source], signed in or not. */
internal class NovelPageFixture(val harness: ChapterSyncHarness, scope: CoroutineScope, background: CoroutineScope,
    page: PageSetup) {
    val links = LinkRepository(harness.fixture.handler)
    val pages: NovelPageRepository
    val edits: NovelEditRepository
    val marks: ChapterMarkRepository
    val refresh: NovelRefreshRepository
    var syncRequests = 0
    val covers = CoverCache { createTempDirectory().toFile() }

    /** The downloads over the page's database, run in the test's background. */
    val downloads = DownloadTestbed.over(harness.fixture, background, page.worker)
    val downloadedOnly = MutableStateFlow(false)

    /** The site of every novel, which an extension installed or removed changes. */
    val site = MutableStateFlow(NovelSite(page.stored, page.source))

    init {
        val handler = harness.fixture.handler
        val library = harness.preferences
        val categories = CategoryRepository(handler)
        val novelCategories = NovelCategoryRepository(handler)
        val updateNovel = UpdateNovel(harness.novels, FetchInterval(GetChaptersByNovelId(harness.chapters)),
            harness.clock)
        val getCategories = GetCategories(categories, novelCategories)
        val setCategories = SetNovelCategories(novelCategories)
        val flags = SetNovelChapterFlags(harness.novels)
        val interactors = NovelInteractors(
            ToggleFavorite(updateNovel, GetDuplicateLibraryNovel(LibraryRepository(handler)), getCategories,
                setCategories, library, LibraryFollowUps(covers) {}),
            SetReadStatus(harness.chapters), UpdateChapter(harness.chapters), flags,
            SetNovelDefaultChapterFlags(library, flags, LibraryRepository(handler)), UpdateNovelNotes(harness.novels),
            updateNovel, getCategories, setCategories,
            UpdateNovelFromRemote(harness.novels, harness.sync, library, CoverCache { createTempDirectory().toFile() }),
            harness.sync, harness.insertServerChapters)
        // The lane stays asleep: a test never reaches WorkManager.
        val requests = LinkRequests(LinkJobRepository(handler), LinkSession(handler, MutableStateFlow(false)),
            { _, _ -> error("The lane never runs signed out") }, harness.clock)
        val server = NovelServer(ServerChapterList(page.editions, harness.insertServerChapters),
            ServerLookup(page.sheets, links, harness.clock), links, requests, MutableStateFlow(page.signedIn)) {
            syncRequests++
        }

        pages = NovelPageRepository(harness.novels, harness.chapters, links, { site }, library, page.worker)
        edits = NovelEditRepository(interactors, harness.novels, scope, harness.clock)

        val listing = ChapterDownloads(downloads.manager, downloadedOnly)

        marks = ChapterMarkRepository(interactors, library) { listing }
        refresh = NovelRefreshRepository(interactors, server, harness.clock, page.io ?: page.worker)
    }

    fun viewModel(novelId: Long, fromSource: Boolean = false) = NovelViewModel(
        SavedStateHandle(mapOf("novelId" to novelId, "fromSource" to fromSource)), pages, edits, marks, refresh,
        AwaitNovelLink(CommunityPickRepository(harness.fixture.handler), { onLink(it) }, {}, budget = 1.seconds))

    /** What the link lane does of a novel the member asks the reviews of. */
    var onLink: suspend (Long) -> Unit = {}
}

/** What the page reads beyond the database: the site, the server's list, the sign-in, and its worker. */
internal data class PageSetup(
    val source: CatalogueSource? = null,
    val editions: EditionChapterApi = unusedApi(),
    val sheets: SheetApi = unusedApi(),
    val stored: StoredSource? = null,
    val signedIn: Boolean = false,
    val worker: CoroutineDispatcher,
    /** Where the site is read; the worker when null. */
    val io: CoroutineDispatcher? = null,
)

/** What the page tells the member at its foot. */
private fun NovelViewModel.told() = uiState.value.notices.map { it.message }

private fun page(vararg numbers: Int) = numbers.map { SChapter("/chapter/$it", "Chapter $it", it.toFloat()) }

@OptIn(ExperimentalCoroutinesApi::class)
internal open class NovelViewModelTestBase {
    @get:Rule
    val main = MainDispatcherRule()

    protected suspend fun TestScope.fixture(setup: (PageSetup) -> PageSetup = { it }): NovelPageFixture {
        // Robolectric's class loader does not see the SQLite driver the JVM registered.
        Class.forName("org.sqlite.JDBC")

        val harness = ChapterSyncHarness(DatabaseFixture.open())

        // The writes the page leaves to the app's scope run as the test's own work, which it waits for.
        return NovelPageFixture(harness, this, backgroundScope, setup(PageSetup(worker = main.dispatcher)))
    }

    protected fun TestScope.watch(model: NovelViewModel): List<NovelChapterList> {
        val lists = mutableListOf<NovelChapterList>()

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            model.uiState.map { it.list }.distinctUntilChanged().collect { lists += it }
        }

        return lists
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
internal class NovelViewModelTest : NovelViewModelTestBase() {
    @Test
    fun aNovelWithItsRowsDrawsThemInOneEmissionWithoutTheSite() = runTest {
        val page = fixture()
        val novel = page.harness.listedBefore(page.harness.fixture.novel())

        page.harness.fixture.chapters(novel.id, CHIKARI_CHAPTERS)

        val model = page.viewModel(novel.id)
        val lists = watch(model)

        advanceUntilIdle()

        // The screen's first state already holds every row: the list never shows empty, then full.
        assertEquals(listOf(CHIKARI_CHAPTERS), lists.map { it.chapters.size })
        assertEquals(novel.title, model.uiState.value.novel?.title)
        assertTrue(model.uiState.value.listLoaded)
    }

    @Test
    fun aNovelOpenedFromASourceTellsItsPageSoItsDescriptionOpensExpanded() = runTest {
        val page = fixture()
        val novel = page.harness.listedBefore(page.harness.fixture.novel())

        page.harness.fixture.chapters(novel.id, CHIKARI_CHAPTERS)

        val fromSource = page.viewModel(novel.id, fromSource = true)
        val fromLibrary = page.viewModel(novel.id)

        watch(fromSource)
        watch(fromLibrary)
        advanceUntilIdle()

        assertTrue(fromSource.uiState.value.fromSource)
        assertFalse(fromLibrary.uiState.value.fromSource)
    }

    @Test
    fun theReviewsOfANovelTheServerDoesNotKnowOpenOnceItIsLinked() = runTest {
        val page = fixture { it.copy(signedIn = true) }
        val novel = page.harness.listedBefore(page.harness.fixture.novel())
        val model = page.viewModel(novel.id)

        page.onLink = { page.harness.fixture.linkNovel(it, SERVER_NOVEL) }
        watch(model)
        advanceUntilIdle()

        val before = model.uiState.value

        model.onAction(NovelAction.AskReviews)
        advanceUntilIdle()

        assertTrue(before.reviews.askable && before.figures == null)
        assertEquals(ReviewsLink(askable = true, open = SERVER_NOVEL), model.uiState.value.reviews)
        assertEquals(emptyList<UiText>(), model.told())
    }

    @Test
    fun theReviewsOfANovelTheServerCannotNameSaySoAndAreForgottenOnceThePageIsLeft() = runTest {
        val page = fixture { it.copy(signedIn = true) }
        val novel = page.harness.listedBefore(page.harness.fixture.novel())
        val model = page.viewModel(novel.id)

        watch(model)
        advanceUntilIdle()
        model.onAction(NovelAction.AskReviews)
        advanceUntilIdle()

        assertEquals(listOf(UiText.Resource(R.string.ui_community_link_pending)), model.told())
        assertEquals(ReviewsLink(askable = true), model.uiState.value.reviews)

        model.onAction(NovelAction.AskReviews)
        model.onAction(NovelAction.Left)
        advanceUntilIdle()

        assertEquals(1, model.told().size)
    }

    @Test
    fun aPullToRefreshStartsASyncBesideTheSitesList() = runTest {
        val source = PagedSource(listOf(page(2, 1)))
        val page = fixture { it.copy(source = PagedCatalogue(source)) }
        val novel = page.harness.fixture.novel()
        val model = page.viewModel(novel.id)

        watch(model)
        advanceUntilIdle()
        model.onAction(NovelAction.Refresh)
        advanceUntilIdle()

        assertEquals(1, page.syncRequests)
    }

    @Test
    fun aNovelIsLookedUpAtTheAddressItsExtensionGaveItAndNeverOnAServerOfTheReader() = runTest {
        val asked = mutableListOf<String>()
        val sheets = object : SheetApi by unusedApi() {
            override suspend fun lookup(sheetLookupRequest: SheetLookupRequest): List<SheetLookupResponse> {
                asked += sheetLookupRequest.propertyEntries.map { it.address }

                return emptyList()
            }
        }

        val page = fixture { it.copy(sheets = sheets, signedIn = true) }
        val novel = page.harness.fixture.novel().copy(url = "https://alpha.example.org/fiction/1")
        val stored = StoredSource(novel.source, "lnreader:alpha", "lnreader:alpha", "Alpha", "en", installed = true)

        page.refresh.lookUp(novel, NovelSite(stored, null))
        page.refresh.lookUp(novel, NovelSite(stored, null, personal = true))

        assertEquals(listOf(novel.url), asked)
    }

    @Test
    fun aPullToRefreshReadsTheRatingAgainHoweverRecentTheOneShown() = runTest {
        var rating = 4.0
        val sheets = object : SheetApi by unusedApi() {
            override suspend fun lookup(sheetLookupRequest: SheetLookupRequest) =
                listOf(SheetLookupResponse("/novel", rating, 70, 7, 1, 2, "beta"))
        }

        val source = PagedSource(listOf(page(2, 1)))
        val stored = StoredSource(2, "beta", "beta", "Beta", "en", installed = true)
        val page = fixture {
            it.copy(source = PagedCatalogue(source), stored = stored, sheets = sheets, signedIn = true)
        }

        val novel = page.harness.listedBefore(page.harness.fixture.novel())
        page.links.saveLookup(novel.id, null, NovelFigures(rating, 1, 2, page.harness.clock.now()))

        val model = page.viewModel(novel.id)
        watch(model)
        advanceUntilIdle()
        rating = 5.0
        model.onAction(NovelAction.Refresh)
        advanceUntilIdle()

        assertEquals(5.0, page.links.getNovelLink(novel.id)?.figures?.rating)
    }

    @Test
    fun theSiteIsReadOnTheDispatcherOfTheSitesNotOnTheMainThread() = runTest {
        val site = StandardTestDispatcher(testScheduler, "site")
        val source = PagedSource(listOf(page(2, 1)))
        val page = fixture { it.copy(source = PagedCatalogue(source), io = site) }
        val novel = page.harness.fixture.novel()
        val readOn = mutableListOf<ContinuationInterceptor?>()

        source.beforePage = { readOn += currentCoroutineContext()[ContinuationInterceptor] }

        val model = page.viewModel(novel.id)

        watch(model)
        advanceUntilIdle()

        assertEquals(listOf<ContinuationInterceptor?>(site), readOn)
        assertEquals(2, model.uiState.value.list.chapters.size)
    }

    @Test
    fun anIncompleteListIsFetchedFromTheSiteEvenWithPulledRows() = runTest {
        val source = PagedSource(listOf(page(12, 11, 10, 9, 8, 7), page(6, 5, 4, 3, 2, 1)))
        val page = fixture { it.copy(source = PagedCatalogue(source)) }
        val novel = page.harness.fixture.novel()

        page.harness.fixture.chapters(novel.id, 10)

        val model = page.viewModel(novel.id)

        watch(model)
        advanceUntilIdle()

        assertNotNull(page.harness.novels.getNovelById(novel.id).chapterListCompleteAt)
        assertEquals(12, model.uiState.value.list.chapters.size)
    }

    @Test
    fun theServersListShowsAtOnceAndTheSiteConfirmsItWithoutMovingIt() = runTest {
        val shown = mutableListOf<Pair<Int, Boolean>>()
        val source = PagedSource(listOf(page(6, 5), page(4, 3), page(2, 1))).apply { pageMillis = PAGE_MILLIS }
        val page = fixture { it.copy(source = PagedCatalogue(source), editions = FakeEditions(1..6), signedIn = true) }
        val novel = page.harness.fixture.novel()

        page.links.setNovelIds(novel.id, serverNovelId = 7, serverEditionId = 70)

        val model = page.viewModel(novel.id)

        source.beforePage = { _ -> model.uiState.value.let { shown += it.list.chapters.size to it.refresh.turning } }
        watch(model)
        advanceUntilIdle()

        val confirmed = model.uiState.value.list.chapters

        // The count never moves page by page, and the indicator at the top turns meanwhile, as on Mihon's page
        assertEquals(1, shown.map { it.first }.distinct().size)
        assertTrue(shown.size == 3 && shown.all { it.second })
        assertTrue(confirmed.size == 6 && confirmed.none { it.provisional })
        assertFalse(model.uiState.value.refresh.turning)
    }

    @Test
    fun aSiteWhoseAnswersCannotBeReadSaysItsListFailed() = runTest {
        val source = PagedSource(listOf(page(2, 1))).apply {
            beforePage = { throw IllegalArgumentException("No JSON") }
        }

        val site = DetailsOf(PagedCatalogue(source)) { throw IllegalArgumentException("No JSON") }
        val page = fixture { it.copy(source = site) }
        val model = page.viewModel(page.harness.fixture.novel().id)

        watch(model)
        advanceUntilIdle()
        model.onAction(NovelAction.Refresh)
        advanceUntilIdle()

        assertEquals(RefreshStatus(ChapterListPhase.FAILED), model.uiState.value.refresh)
        // Once when the page opened and once for the refresh, though the details failed each time beside the list
        assertEquals(List(2) { UiText.Resource(R.string.error_site_failed_message) }, model.told())
    }

    @Test
    fun aRefreshWhoseDetailsFailSaysWhatTheSiteAnsweredThoughTheListCame() = runTest {
        var down = false
        val site = DetailsOf(PagedCatalogue(PagedSource(listOf(page(2, 1))))) {
            if (down) throw HttpException(500, "https://site.test/novel") else it
        }

        val page = fixture { it.copy(source = site) }
        val model = page.viewModel(page.harness.fixture.novel().id)

        watch(model)
        advanceUntilIdle()

        val opened = model.told()

        down = true
        model.onAction(NovelAction.Refresh)
        advanceUntilIdle()

        assertEquals(emptyList<UiText>(), opened)
        assertEquals(listOf(UiText.Resource(R.string.error_site_http_message, listOf(500))), model.told())
        assertEquals(RefreshStatus(), model.uiState.value.refresh)
    }

    @Test
    fun aRefreshTheMemberAsksForReadsTheCoverAgainAtTheSameAddress() = runTest {
        val site = DetailsOf(PagedCatalogue(PagedSource(listOf(page(2, 1))))) {
            it.copy(thumbnailUrl = "https://site.test/cover.jpg")
        }

        val page = fixture { it.copy(source = site) }
        val novel = page.harness.fixture.novel()
        val model = page.viewModel(novel.id)

        watch(model)
        advanceUntilIdle()

        page.harness.novels.update(NovelUpdate(novel.id) { coverLastModified = FLOW_START })
        model.onAction(NovelAction.Refresh)
        advanceUntilIdle()

        val refreshed = page.harness.novels.getNovelById(novel.id)

        assertEquals("https://site.test/cover.jpg", refreshed.thumbnailUrl)
        assertTrue(checkNotNull(refreshed.coverLastModified) > FLOW_START)
    }

    @Test
    fun aRefreshOfANovelWhoseSiteLeftTheIndexSaysItsSourceIsMissing() = runTest {
        val page = fixture()
        val model = page.viewModel(page.harness.listedBefore(page.harness.fixture.novel()).id)

        watch(model)
        advanceUntilIdle()
        model.onAction(NovelAction.Refresh)
        advanceUntilIdle()

        assertEquals(listOf(UiText.Resource(R.string.novel_source_not_installed_description)), model.told())
        assertFalse(model.uiState.value.refresh.turning)
    }

    @Test
    fun aRefreshOfAListedNovelKeepsItsRowsUntilTheSiteHasListedThemAll() = runTest {
        val pages = mutableListOf(page(2, 1))
        val longer = listOf(page(6, 5), page(4, 3), page(2, 1))
        val source = PagedSource(pages).apply { pageMillis = PAGE_MILLIS }
        val page = fixture { it.copy(source = PagedCatalogue(source)) }
        val novel = page.harness.fixture.novel()
        val model = page.viewModel(novel.id)
        val shown = mutableListOf<Int>()

        watch(model)
        advanceUntilIdle()
        pages.clear()
        pages += longer
        source.beforePage = { _ -> shown += model.uiState.value.list.chapters.size }
        model.onAction(NovelAction.Refresh)
        advanceUntilIdle()

        // As Mihon's page: a list already drawn changes once, at the end of the site's list
        assertEquals(listOf(2, 2, 2), shown)
        assertEquals(6, model.uiState.value.list.chapters.size)
    }

    @Test
    fun theHeartAndTheMarksAreOneWriteEach() = runTest {
        val page = fixture()
        val novel = page.harness.listedBefore(page.harness.fixture.novel(favorite = false))
        val chapters = page.harness.fixture.chapters(novel.id, MARKED_AT_ONCE)
        val model = page.viewModel(novel.id)
        val database = page.harness.fixture

        watch(model)
        advanceUntilIdle()

        val writes = buildList {
            listOf(NovelAction.Favorite, NovelAction.Swipe(chapters.first(), ChapterSwipe.ToggleRead),
                NovelAction.SelectAll(true), NovelAction.MarkSelectedRead(true), NovelAction.Favorite,
                NovelAction.ConfirmRemoval(deleteDownloads = false)).forEach {
                val before = database.dirtySignals

                model.onAction(it)
                advanceUntilIdle()
                add(database.dirtySignals - before)
            }
        }

        assertEquals(listOf(1, 1, 0, 1, 0, 1), writes)
        assertTrue(page.harness.chapters.getChaptersByNovelId(novel.id).all { it.read })
        assertFalse(page.harness.novels.getNovelById(novel.id).favorite)
    }

    @Test
    fun theHeartShowsInTheLibraryBeforeItsWriteIsDone() = runTest {
        val page = fixture()
        val novel = page.harness.listedBefore(page.harness.fixture.novel(favorite = false))
        val model = page.viewModel(novel.id)
        val writtenWhenShown = mutableListOf<Boolean>()

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            model.uiState.first { it.novel?.favorite == true }
            writtenWhenShown += page.harness.novels.getNovelById(novel.id).favorite
        }

        advanceUntilIdle()
        model.onAction(NovelAction.Favorite)
        advanceUntilIdle()

        assertEquals(listOf(false), writtenWhenShown)
        assertTrue(page.harness.novels.getNovelById(novel.id).favorite)
    }

    @Test
    fun aNovelOutsideTheLibraryIsDrawnOnceWithTheDefaultChapterSettings() = runTest {
        val page = fixture()
        val novel = page.harness.listedBefore(page.harness.fixture.novel(favorite = false))

        page.harness.fixture.chapters(novel.id, 10)
        page.harness.preferences.sortChapterByAscendingOrDescending.set(ChapterSettings.CHAPTER_SORT_ASC)

        val model = page.viewModel(novel.id)
        val lists = watch(model)

        advanceUntilIdle()

        assertEquals(1 to false, lists.size to model.uiState.value.novel?.sortDescending())
    }

    @Test
    fun aPagePreparedBeforeItsRouteOpensHasItsRowsInItsFirstState() = runTest {
        val page = fixture { it.copy(worker = StandardTestDispatcher(testScheduler)) }
        val novel = page.harness.listedBefore(page.harness.fixture.novel())

        page.harness.fixture.chapters(novel.id, CHIKARI_CHAPTERS)
        RoutePreparation.register(NovelRoute.preparer(this, { page.pages }, { page.marks }))
        RoutePreparation.start(NovelRoute(novel.id, fromSource = false))
        advanceUntilIdle()

        val first = page.viewModel(novel.id).uiState.value

        RoutePreparation.register(null)

        assertEquals(CHIKARI_CHAPTERS to novel.title, first.list.chapters.size to first.novel?.title)
    }

    @Test
    fun closingThePageWritesWhenItWasLastOpened() = runTest {
        val page = fixture()
        val novel = page.harness.listedBefore(page.harness.fixture.novel())
        val store = ViewModelStore()
        val factory = viewModelFactory { initializer { page.viewModel(novel.id) } }

        ViewModelProvider.create(store, factory)[NovelViewModel::class]
        advanceUntilIdle()
        store.clear()
        advanceUntilIdle()

        assertEquals(FLOW_START, page.harness.novels.getNovelById(novel.id).lastOpenedAt)
    }
}
