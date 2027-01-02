package com.novelrealm.mobile.core.data.source.theme

import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.filter.Filter
import com.novelrealm.mobile.core.data.source.filter.FilterLabel
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.http.RateLimitInterceptor
import com.novelrealm.mobile.core.data.source.http.rateLimit
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.novel.SNovelUpdate
import com.novelrealm.mobile.core.sitenetwork.cloudflare.ChallengeSolver
import com.novelrealm.mobile.core.sitenetwork.cloudflare.CloudflareInterceptor
import com.novelrealm.mobile.core.sitenetwork.ratelimit.HostRateLimits
import com.novelrealm.mobile.core.sitenetwork.ratelimit.RateLimitInterceptor as HostRateLimitInterceptor
import com.novelrealm.mobile.core.sitenetwork.webview.AndroidCookieJar
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val SITE = SiteDefinition(
    schema = 1,
    revision = 1,
    minAppEngine = 1,
    key = "example",
    name = "Example",
    language = "en",
    baseUrl = "https://example.org",
    theme = "madara",
)

private val LATER = Interceptor { it.proceed(it.request()) }

private val OF_THE_SOURCE = Interceptor { it.proceed(it.request()) }

/** Never asked: the tests that use it only read the order of the interceptors. */
private object NoSolver : ChallengeSolver {
    override fun prepare(): Boolean = false

    override fun solve(request: Request, clearance: String?) = Unit
}

/**
 * A source of the example site: its search answers the query it got, its addresses one novel each, described by the
 * address asked, and its filters are the names [genres] answers.
 */
private class ExampleSource(
    site: SiteDefinition,
    cache: FilterDataCache,
    network: OkHttpClient = OkHttpClient(),
    override val versionId: Int = 1,
    private val genres: (() -> JsonElement)? = null,
) : KeiSource(site, network, cache) {

    override val supportsFilterFetching: Boolean get() = genres != null

    override suspend fun fetchFilterData(): JsonElement = checkNotNull(genres)()

    override fun getFilterList(data: JsonElement?): FilterList =
        FilterList(data?.jsonArray.orEmpty().map { Filter.Header(it.jsonPrimitive.content) })

    override fun OkHttpClient.Builder.configureClient(): OkHttpClient.Builder =
        rateLimit(2).addInterceptor(OF_THE_SOURCE).addNetworkInterceptor(LATER)

    override suspend fun getPopularNovel(page: Int) = NovelsPage(emptyList(), hasNextPage = false)

    override suspend fun getLatestUpdates(page: Int) = NovelsPage(emptyList(), hasNextPage = false)

    override suspend fun getSearchNovelList(page: Int, query: String, filters: FilterList) =
        NovelsPage(listOf(SNovel(url = "/search", title = query)), hasNextPage = false)

    override suspend fun getNovelByUrl(url: HttpUrl) =
        SNovel(url = url.encodedPath, title = "Opened", description = url.toString())

    override suspend fun getNovelUpdate(
        novel: SNovel,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ) = SNovelUpdate(novel, chapters)

    override suspend fun getChapterText(chapter: SChapter) = ""
}

class KeiSourceTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val answers = ArrayDeque<JsonElement>()

    private fun source(site: SiteDefinition = SITE, network: OkHttpClient = OkHttpClient()) =
        ExampleSource(site, FilterDataCache(File(folder.root, "filters.json"), CoroutineScope(Job())), network)

    @Test
    fun theIdIsMihonsHashOfTheKeyOfTheSiteSoThatARenameKeepsIt() {
        val digest = MessageDigest.getInstance("MD5").digest("example".toByteArray())
        val mihonId = (0..7).map { digest[it].toLong() and 0xff shl 8 * (7 - it) }.reduce(Long::or) and Long.MAX_VALUE

        assertEquals(mihonId, source().id)
        assertEquals(source().id, source(SITE.copy(name = "Example Renamed")).id)
        assertNotEquals(source().id, source(SITE.copy(key = "example-fr", language = "fr")).id)
    }

    @Test
    fun aNewVersionOfTheSourceKeepsItsId() {
        val cache = FilterDataCache(File(folder.root, "filters.json"), CoroutineScope(Job()))

        assertEquals(source().id, ExampleSource(SITE, cache, versionId = 2).id)
    }

    @Test
    fun theSourceIsTheSiteOfItsFile() {
        val source = source()

        assertEquals("Example", source.name)
        assertEquals("en", source.lang)
        assertEquals("https://example.org", source.baseUrl)
        assertEquals("https://example.org/", source.headers["Referer"])
    }

    @Test
    fun aQueryThatIsAnAddressOpensItRatherThanSearching() = runTest {
        val opened = source().getSearchNovel(1, "https://example.org/novel/a-river/", FilterList())
        val searched = source().getSearchNovel(1, "a river", FilterList())

        assertEquals(listOf("/novel/a-river/"), opened.novels.map { it.url })
        assertEquals(listOf("a river"), searched.novels.map { it.title })
    }

    @Test
    fun anAddressOfAnyHostOfTheSiteOpensAtItsOwnHostAndOneOfAnotherSiteOpensNothing() = runTest {
        val source = source(SITE.copy(mirrors = listOf("https://example.net")))
        val opened = listOf("www.example.org", "example.net", "www.example.net", "m.example.org").map { host ->
            source.getSearchNovel(1, "http://$host/novel/a-river/?from=home", FilterList()).novels.single()
        }

        val elsewhere = source.getSearchNovel(1, "https://notexample.org/novel/a-river/", FilterList())

        assertEquals(setOf("https://example.org/novel/a-river/?from=home"), opened.mapTo(HashSet()) { it.description })
        assertEquals(emptyList<SNovel>(), elsewhere.novels)
    }

    @Test
    fun dataThatGivesNoFilterIsAskedAgainRatherThanKept() = runTest {
        val file = File(folder.root, "filters.json")
        val scope = CoroutineScope(Job() + UnconfinedTestDispatcher(testScheduler))
        val source = ExampleSource(SITE, FilterDataCache(file, scope), genres = { answers.removeFirst() })

        answers.addLast(JsonObject(emptyMap()))
        answers.addLast(JsonArray(emptyList()))
        answers.addLast(JsonArray(listOf(JsonPrimitive("Fantasy"))))

        val hints = List(2) { source.getFilterList().map { filter -> filter.name } }
        val keptMeanwhile = file.exists()

        source.getFilterList()

        assertEquals(List(2) { listOf(FilterLabel.FETCH_HINT.key) }, hints)
        assertFalse(keptMeanwhile)
        assertEquals(listOf("Fantasy"), source.getFilterList().map { it.name })
    }

    @Test
    fun dataKeptThatNoLongerReadsIsFetchedAgainHoweverYoung() = runTest {
        val file = File(folder.root, "filters.json").apply { writeText("{}") }
        val scope = CoroutineScope(Job() + UnconfinedTestDispatcher(testScheduler))
        val source = ExampleSource(SITE, FilterDataCache(file, scope), genres = { answers.removeFirst() })

        answers.addLast(JsonArray(listOf(JsonPrimitive("Fantasy"))))

        val before = source.getFilterList().map { it.name }

        assertEquals(listOf(FilterLabel.FETCH_HINT.key), before)
        assertEquals(listOf("Fantasy"), source.getFilterList().map { it.name })
    }

    @Test
    fun theRateLimitOfTheSourceIsTheLastNetworkInterceptor() {
        val interceptors = source().client.networkInterceptors

        assertTrue(LATER in interceptors)
        assertTrue(interceptors.last() is RateLimitInterceptor)
    }

    @Test
    fun theInterceptorsOfTheSourceRunBeforeCloudflareThenTheBudgetOfTheHost() {
        val sites = OkHttpClient.Builder()
            .addInterceptor(CloudflareInterceptor(AndroidCookieJar(), NoSolver))
            .addInterceptor(HostRateLimitInterceptor(HostRateLimits { 0L }))
            .build()

        val interceptors = source(network = sites).client.interceptors

        assertTrue(OF_THE_SOURCE in interceptors)
        assertTrue(interceptors[interceptors.size - 2] is CloudflareInterceptor)
        assertTrue(interceptors.last() is HostRateLimitInterceptor)
    }

    @Test
    fun withoutDataToFetchTheFiltersAreThoseOfTheSource() = runTest {
        assertEquals(emptyList<Any>(), source().getFilterList().list)
    }
}
