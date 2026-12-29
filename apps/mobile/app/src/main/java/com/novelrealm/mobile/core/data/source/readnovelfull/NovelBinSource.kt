package com.novelrealm.mobile.core.data.source.readnovelfull

import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.http.rateLimit
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.text.ChapterTextRules
import com.novelrealm.mobile.core.data.source.text.CleanupRules
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.sitenetwork.ratelimit.RateLimit
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** A novel is at `/b/<slug>`, and its chapters below it. */
private const val NOVEL_SEGMENT = "b"

/** The segments the site answers the page of a novel at: its links have named `/book/<slug>` at times. */
private val NOVEL_SEGMENTS = setOf(NOVEL_SEGMENT, "book")

/** Two requests a second at most, the pace keiyoushi gives most of the sites it limits. */
private const val PERMITS_PER_SECOND = 2

/**
 * The interval between two searches LNReader keeps for the sites of the template, which throttle their search: found
 * by trial to bring no 429, it holds the search alone, apart from the pace of the other pages.
 */
private val SEARCH_INTERVAL = 3400.milliseconds

/** The ad slots the site's script fills inside the text of a chapter. */
private val AD_SLOTS = listOf(".js-ad-slot", "[data-ad-slot]")

/** The button of a chapter to buy with coins, and the flag of the reader's script that hides the text until then. */
private const val BUY_BUTTON = "#btn-buy-chapter"
private val NEEDS_BUYING = Regex("""need_buy_chapter\s*:\s*true""")

/** The badge the chapter archive gives a chapter sold for coins: premium or platinum. */
private const val SOLD_CHAPTER = ".chapter-tier-badge--premium, .chapter-tier-badge--platinum"

/** A list thumbnail, `/novel_80_113/<slug>.jpg`, and the cover of the novel's page, `/novel/<slug>.jpg`. */
private val THUMBNAIL_SIZE = Regex("""/novel_\d+_\d+/""")
private const val FULL_COVER = "/novel/"

/**
 * The host of images the pages of the site still name, which no longer exists in its DNS, and its sister host, which
 * serves the same files at the same paths without a Referer.
 */
private const val DEAD_IMAGE_HOST = "images.novelbin.com"
private const val IMAGE_HOST = "images.nbreader.com"

/**
 * novelbin.com, a site of the readnovelfull template: its novels at `/b/<slug>`, the id of a novel in the chapter
 * archive being its slug. The search and its filters are those of [novelBinSearchUrl].
 */
class NovelBinSource(site: SiteDefinition, network: OkHttpClient, filterCache: FilterDataCache) :
    ReadNovelFull(site, network, filterCache) {

    override val popularPath: String = "/sort/top-view-novel"

    override val latestPath: String = "/sort/latest"

    override val textRules: ChapterTextRules = ChapterTextRules(
        bodySelectors = listOf("#chr-content"),
        cleanup = CleanupRules().let { it.copy(removeAds = it.removeAds + AD_SLOTS) },
    )

    override val pages: ReadNovelFullPages = ReadNovelFullPages(
        coverOf = { cover -> liveImage(cover.replace(THUMBNAIL_SIZE, FULL_COVER)) },
        lockedChapterSelector = SOLD_CHAPTER,
        isLockedPage = ::asksToBuy,
    )

    override val hostBudgets: List<RateLimit> = listOf(RateLimit(PERMITS_PER_SECOND, 1.seconds))

    // The paces of the site hold its own host alone, as keiyoushi's rateLimitHost: its covers, served by another host,
    // go through this client too, as in Mihon, and would hold the pages behind them.
    override fun OkHttpClient.Builder.configureClient(): OkHttpClient.Builder {
        val host = baseUrl.toHttpUrl().host

        return rateLimit(1, SEARCH_INTERVAL) { it.host == host && it.encodedPath == "/$SEARCH_PATH" }
            .rateLimit(PERMITS_PER_SECOND, 1.seconds) { it.host == host }
    }

    // A novel saved before the site lost its host of images keeps the old address of its cover.
    override fun imageUrl(url: HttpUrl): HttpUrl =
        if (url.host == DEAD_IMAGE_HOST) url.newBuilder().host(IMAGE_HOST).build() else url

    private fun liveImage(address: String): String =
        address.toHttpUrlOrNull()?.let { imageUrl(it).toString() } ?: address

    override fun searchUrl(page: Int, query: String, filters: FilterList): HttpUrl =
        novelBinSearchUrl(baseUrl.toHttpUrl(), page, query, filters)

    override fun getFilterList(data: JsonElement?): FilterList = novelBinFilters()

    // A novel has one address whichever its row names, or the library would hold it twice.
    override fun novelFromElement(element: Element): SNovel? = super.novelFromElement(element)?.let { novel ->
        novel.copy(url = (baseUrl + novel.url).toHttpUrlOrNull()?.let(::novelPathOf) ?: novel.url)
    }

    override fun novelPathOf(url: HttpUrl): String? = url.pathSegments
        .takeIf { it.size >= 2 && it[0] in NOVEL_SEGMENTS && it[1].isNotBlank() }
        ?.let { "/$NOVEL_SEGMENT/${it[1]}" }

    override fun novelIdOf(novel: SNovel): String? =
        novel.url.removePrefix("/$NOVEL_SEGMENT/").substringBefore('/').takeIf(String::isNotBlank)
}

private fun asksToBuy(page: Document): Boolean =
    page.selectFirst(BUY_BUTTON) != null || page.select("script").any { NEEDS_BUYING.containsMatchIn(it.data()) }
