package com.novelrealm.mobile.core.data.source.browse

import androidx.paging.PagingSource
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.source.CachingSite
import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.http.get
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.novel.SNovelUpdate
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.registry.rows
import com.novelrealm.mobile.core.database.DatabaseFixture
import java.io.IOException
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val PAGE_SIZE = 25

private const val POPULAR = "/popular"

private const val UNREADABLE = "markup the source no longer reads"

private const val LIBRARY_QUERY = "FROM libraryView"

private const val ORIGINAL = "archiveofourown"

private const val VARIANT = "archiveofourown-fr"

private fun novel(url: String) = SNovel(url, url.removePrefix("/"))

private fun site(key: String, language: String) = SiteDefinition(schema = 1, revision = 1, minAppEngine = 1, key = key,
    name = "Archive", language = language, baseUrl = "https://archiveofourown.org", kotlin = "ArchiveOfOurOwn")

private val FAMILY = ExtensionCatalog.EMPTY.copy(revision = 1,
    sites = listOf(site(ORIGINAL, "en"), site(VARIANT, "fr")), families = mapOf(VARIANT to ORIGINAL))

/** A source whose listings answer [pages] by number, and fail past them as a site offline would. */
private class PagedSource(private val pages: Map<Int, NovelsPage>, override val id: Long = 1L) : CatalogueSource {
    val requests = mutableListOf<String>()

    override val name = "Paged"
    override val lang = "en"
    override val supportsLatest = true

    override suspend fun getPopularNovel(page: Int) = answer("popular", page)

    override suspend fun getLatestUpdates(page: Int) = answer("latest", page)

    override suspend fun getSearchNovel(page: Int, query: String, filters: FilterList) = answer("search $query", page)

    override suspend fun getNovelUpdate(
        novel: SNovel,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SNovelUpdate = error("A listing reads no novel")

    override suspend fun getChapterText(chapter: SChapter): String = error("A listing reads no chapter")

    private fun answer(listing: String, page: Int): NovelsPage {
        requests += "$listing $page"

        return pages[page] ?: throw IOException("offline")
    }
}

/** A source that lists the addresses its site gives, one a line, through a client with a cache. */
private class CachedListing(private val site: CachingSite) : HttpSource(site.client) {
    override val baseUrl: String get() = site.baseUrl
    override val name = "Cached"
    override val lang = "en"
    override val supportsLatest = false

    override suspend fun getPopularNovel(page: Int): NovelsPage {
        val body = client.get(baseUrl + POPULAR, headers).use { it.body.string() }

        if (body == UNREADABLE) throw IOException("The page changed")

        return NovelsPage(body.lines().filter(String::isNotBlank).map(::novel), hasNextPage = false)
    }

    override suspend fun getLatestUpdates(page: Int): NovelsPage = error("The site has no latest updates")

    override suspend fun getSearchNovel(page: Int, query: String, filters: FilterList): NovelsPage =
        error("The site has no search")

    override suspend fun getNovelUpdate(
        novel: SNovel,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SNovelUpdate = error("A listing reads no novel")

    override suspend fun getChapterText(chapter: SChapter): String = error("A listing reads no chapter")
}

class SourcePagingSourceTest {

    @get:Rule
    val folder = TemporaryFolder()

    private var opened: BrowseRowsFixture? = null

    /** The rows of the test's database, opened by its first paging. */
    private suspend fun rows(): BrowseRowsFixture =
        opened ?: BrowseRowsFixture(DatabaseFixture.open(), folder.newFolder("covers")).also { opened = it }

    private suspend fun TestScope.pagingOf(source: CatalogueSource, listing: SourceListing) =
        SourcePagingSource(source, listing, rows().browsed.networkToLocalNovel, StandardTestDispatcher(testScheduler))

    private suspend fun SourcePagingSource.loadPage(key: Int?) =
        load(PagingSource.LoadParams.Refresh(key, PAGE_SIZE, placeholdersEnabled = false))

    private suspend fun TestScope.firstPage(source: CatalogueSource): List<Novel> =
        (pagingOf(source, SourceListing.Popular).loadPage(null) as PagingSource.LoadResult.Page).data

    @Test
    fun eachListingAsksItsOwnPagesFromTheFirst() = runTest {
        val source = PagedSource(mapOf(1 to NovelsPage(listOf(novel("/a")), hasNextPage = false)))

        pagingOf(source, SourceListing.Popular).loadPage(null)
        pagingOf(source, SourceListing.Latest).loadPage(null)
        pagingOf(source, SourceListing.Search("sea", FilterList())).loadPage(null)

        assertEquals(listOf("popular 1", "latest 1", "search sea 1"), source.requests)
    }

    @Test
    fun aNovelListedAgainOnALaterPageShowsOnce() = runTest {
        val source = PagedSource(mapOf(
            1 to NovelsPage(listOf(novel("/a"), novel("/b")), hasNextPage = true),
            2 to NovelsPage(listOf(novel("/b"), novel("/c")), hasNextPage = false),
        ))

        val paging = pagingOf(source, SourceListing.Popular)

        val first = paging.loadPage(null) as PagingSource.LoadResult.Page
        val second = paging.loadPage(first.nextKey) as PagingSource.LoadResult.Page

        assertEquals(listOf("/a", "/b"), first.data.map { it.url })
        assertEquals(2, first.nextKey)
        assertEquals(listOf("/c"), second.data.map { it.url })
        assertEquals(null, second.nextKey)
    }

    @Test
    fun anEmptyPageIsNoResultsAndAFailedOneCarriesItsError() = runTest {
        val source = PagedSource(mapOf(1 to NovelsPage(emptyList(), hasNextPage = false)))

        val empty = pagingOf(source, SourceListing.Popular).loadPage(null) as PagingSource.LoadResult.Error
        val failed = pagingOf(source, SourceListing.Popular).loadPage(2) as PagingSource.LoadResult.Error

        assertTrue(empty.throwable is NoResultsException)
        assertTrue(failed.throwable is IOException)
    }

    @Test
    fun aPageThatFailedOrHeldNothingLeavesTheCacheSoTheRetryAsksTheSiteAgain() = runTest {
        val site = CachingSite(folder.newFolder("cache"))
        val answers = mutableListOf(UNREADABLE, "", "/a")
        val source = CachedListing(site).also { site.answer = { answers.first() } }

        val results = site.use {
            List(answers.size) { pagingOf(source, SourceListing.Popular).loadPage(null).also { answers.removeAt(0) } }
        }

        assertTrue((results[0] as PagingSource.LoadResult.Error).throwable is IOException)
        assertTrue((results[1] as PagingSource.LoadResult.Error).throwable is NoResultsException)
        assertEquals(listOf("/a"), (results[2] as PagingSource.LoadResult.Page).data.map { it.url })
        assertEquals(3, site.hits(POPULAR))
    }

    @Test
    fun aPageIsStoredAsRowsThatANovelListedAgainFinds() = runTest {
        val source = PagedSource(mapOf(1 to NovelsPage(listOf(novel("/a"), novel("/b")), hasNextPage = false)))

        val first = firstPage(source)
        val again = firstPage(source)

        assertTrue(first.all { it.id > 0 && !it.favorite })
        assertEquals(first.map { it.id }, again.map { it.id })
        assertEquals(listOf("a", "b"), first.map { rows().novels.getNovelById(it.id).title })
    }

    @Test
    fun aWorkListedByTwoLanguagesOfAFamilyIsOneRowOfTheFamily() = runTest {
        val original = HttpSource.generateId(ORIGINAL)
        val page = mapOf(1 to NovelsPage(listOf(novel("/works/1")), hasNextPage = false))

        rows().sources.store(FAMILY.rows())

        val french = firstPage(PagedSource(page, id = HttpSource.generateId(VARIANT))).single()
        val english = firstPage(PagedSource(page, id = original)).single()

        assertEquals(original, french.source)
        assertEquals(french.id, english.id)
    }

    /** Every source of a site opens any address of it, whatever the language of the novel there. */
    @Test
    fun aNovelFoundByItsAddressIsNotInTheLanguageOfTheVariantThatOpenedIt() = runTest {
        val variant = HttpSource.generateId(VARIANT)
        val source = PagedSource(mapOf(1 to NovelsPage(listOf(novel("/works/1")), hasNextPage = false)), id = variant)
        val address = SourceListing.Search("https://archiveofourown.org/works/1", FilterList())

        rows().sources.store(FAMILY.rows())
        pagingOf(source, address).loadPage(null)

        assertEquals(null, rows().novels.getNovelByUrlAndSourceId("/works/1", HttpSource.generateId(ORIGINAL))?.variant)

        val searched = pagingOf(source, SourceListing.Search("sea", FilterList())).loadPage(null)

        assertEquals(variant, (searched as PagingSource.LoadResult.Page).data.single().listedBy)
    }

    @Test
    fun aPageOfTwentyFiveNovelsRunsTheLibraryAgainOnce() = runTest {
        val rows = rows()
        val source = PagedSource(mapOf(1 to NovelsPage(List(PAGE_SIZE) { novel("/n$it") }, hasNextPage = true)))

        rows.library.getLibraryNovelAsFlow().launchIn(backgroundScope)
        runCurrent()

        val before = rows.fixture.driver.queriesOf(LIBRARY_QUERY)

        assertEquals(PAGE_SIZE, firstPage(source).size)
        runCurrent()
        assertEquals(before + 1, rows.fixture.driver.queriesOf(LIBRARY_QUERY))
    }
}
