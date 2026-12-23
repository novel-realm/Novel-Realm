package com.novelrealm.mobile.core.data.source.royalroad

import com.novelrealm.mobile.core.data.source.behaviour.isLocked
import com.novelrealm.mobile.core.data.source.catalogue.ChapterTextException
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.http.get
import com.novelrealm.mobile.core.data.source.http.rateLimit
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.novel.SNovelUpdate
import com.novelrealm.mobile.core.data.source.online.asJsoup
import com.novelrealm.mobile.core.data.source.text.ChapterBodyReader
import com.novelrealm.mobile.core.data.source.text.ChapterTextRules
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.data.source.theme.KeiSource
import com.novelrealm.mobile.core.sitenetwork.ratelimit.RateLimit
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.jsoup.nodes.Document

/**
 * Two requests a second at most, the pace keiyoushi gives most of the sites it limits, which browsing, reading, the
 * downloads and the updates share.
 */
private const val PERMITS_PER_SECOND = 2

/** The lists of the site the catalogue reads: the popular fictions of the week, and those updated last. */
private const val POPULAR_LIST = "weekly-popular"
private const val LATEST_LIST = "latest-updates"
private const val SEARCH = "search"

/**
 * The text of a chapter: any text of its body, a notice of a few words included, since the list of the fiction tells
 * the locked chapters and the checks of Anubis and Cloudflare are caught before the body is read. The default cleanup
 * removes the line the page's own style sheet hides from readers.
 */
private val CHAPTER_TEXT = ChapterTextRules(
    bodySelectors = listOf("div.chapter-inner.chapter-content"),
    minimumTextLength = 1,
)

/**
 * royalroad.com, the site of English web serials, read from its pages: the lists of `/fictions/`, the search with the
 * filters of its form, the page of a fiction with its details and every chapter the script of the page lists, and the
 * text of a chapter. A fiction is kept at `/fiction/<id>` and a chapter at `/fiction/<id>/chapter/<id>`, without the
 * slugs of their titles, which an author changes when renaming them; the source asks the site at the addresses with
 * the slugs it learnt, which the site serves without a redirect.
 */
class RoyalRoadSource(site: SiteDefinition, network: OkHttpClient, filterCache: FilterDataCache) :
    KeiSource(site, network, filterCache) {

    private val bodyReader = ChapterBodyReader(CHAPTER_TEXT)

    private val fictions = RoyalRoadFictions({ path -> page(at(path)) }, System::currentTimeMillis)

    override val hostBudgets: List<RateLimit> = listOf(RateLimit(PERMITS_PER_SECOND, 1.seconds))

    // The pace of the site holds its own host alone, as keiyoushi's rateLimitHost: its covers, served by
    // www.royalroadcdn.com, go through this client too, as in Mihon, and would hold the pages behind them.
    override fun OkHttpClient.Builder.configureClient(): OkHttpClient.Builder {
        val host = siteHost

        return rateLimit(PERMITS_PER_SECOND, 1.seconds) { it.host == host }
    }

    override suspend fun getPopularNovel(page: Int): NovelsPage = listing(list(POPULAR_LIST, page).build(), page)

    override suspend fun getLatestUpdates(page: Int): NovelsPage = listing(list(LATEST_LIST, page).build(), page)

    override suspend fun getSearchNovelList(page: Int, query: String, filters: FilterList): NovelsPage =
        listing(list(SEARCH, page).addSearch(query, filters).build(), page)

    // An address of a fiction or of one of its chapters, or the short link of a chapter, which names no fiction.
    override suspend fun getNovelByUrl(url: HttpUrl): SNovel? {
        val path = url.encodedPath
        val fiction = fictionPathOf(path) ?: path.takeIf(::isShortChapterLink)?.let { fictions.fictionOfChapter(it) }

        return fiction?.let { fictions.page(it, fictionAddressOf(path)).details.getOrThrow() }
    }

    // The page of a fiction holds its details and its whole chapter list.
    override suspend fun getNovelUpdate(
        novel: SNovel,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SNovelUpdate {
        if (!fetchDetails && !fetchChapters) return SNovelUpdate(novel, chapters)

        val page = fictions.page(novel.url, novel.pageAddress)

        return SNovelUpdate(
            novel = if (fetchDetails) page.details.getOrThrow() else novel,
            chapters = if (fetchChapters) page.chapters.getOrThrow() else chapters,
        )
    }

    // Only the list of the fiction tells a locked chapter, and a chapter read from the server comes without its mark.
    override suspend fun getChapterText(chapter: SChapter): String {
        val url = getChapterUrl(chapter)
        val listed = if (chapter.isLocked) chapter else fictions.listed(chapter)

        if (listed?.isLocked == true) throw ChapterTextException.Locked(url)

        return bodyReader.read(page(at(listed?.pageAddress ?: chapter.pageAddress ?: chapter.url)), url)
    }

    override val supportsFilterFetching: Boolean get() = true

    override suspend fun fetchFilterData(): JsonElement = searchTagsOf(page(list(SEARCH, 1).build())).toJson()

    override fun getFilterList(data: JsonElement?): FilterList = royalRoadFilters(data?.let(::searchTagsFrom))

    private val siteHost: String get() = baseUrl.toHttpUrl().host

    private suspend fun listing(url: HttpUrl, page: Int): NovelsPage =
        listingOf(page(url), page).also { fictions.learn(it.novels) }

    private suspend fun page(url: HttpUrl): Document = client.get(url, headers).asJsoup()
}

/** The list [list] of the site, `/fictions/weekly-popular` say, at [page]. */
private fun RoyalRoadSource.list(list: String, page: Int): HttpUrl.Builder = baseUrl.toHttpUrl().newBuilder()
    .addPathSegment("fictions")
    .addPathSegment(list)
    .addQueryParameter("page", page.toString())

/** The address on the site of [path], a path the site or the server gave. */
private fun RoyalRoadSource.at(path: String): HttpUrl =
    checkNotNull(baseUrl.toHttpUrl().resolve(path)) { "$path is no address of $name" }
