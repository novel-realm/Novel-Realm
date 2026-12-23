package com.novelrealm.mobile.core.data.source.wattpad

import com.novelrealm.mobile.core.data.source.catalogue.ChapterTextException
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.http.get
import com.novelrealm.mobile.core.data.source.http.parseAs
import com.novelrealm.mobile.core.data.source.http.rateLimit
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.novel.SNovelUpdate
import com.novelrealm.mobile.core.data.source.online.asJsoup
import com.novelrealm.mobile.core.data.source.text.ChapterBodyReader
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.data.source.theme.KeiSource
import com.novelrealm.mobile.core.sitenetwork.ratelimit.RateLimit
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

/** As the site's own listings. */
private const val PAGE_SIZE = 50

/** The site lists no story past this offset, whatever the next address it gives. */
private const val MAX_OFFSET = 1500

/** Two requests a second at most, half a second apart: robots.txt asks no delay, and a part may take several pages. */
private const val PERMITS_PER_SECOND = 2
private val MIN_INTERVAL = 500.milliseconds

private val wattpadJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    isLenient = true
}

/**
 * Wattpad, in the language of its site file: the stories through `/api/v3/stories`, a story and all its parts in one
 * answer, and the text of a part from its page, which robots.txt lets a reader fetch where it keeps `/apiv2/` for the
 * site. [WattpadPartReader] reads the later pages of a part longer than one; a part sold for coins fails as locked.
 */
class WattpadSource(site: SiteDefinition, network: OkHttpClient, filterCache: FilterDataCache) :
    KeiSource(site, network, filterCache) {

    private val languageId = wattpadLanguageId(site.language)
    private val bodyReader = ChapterBodyReader(PART_TEXT)
    private val partReader = WattpadPartReader { client.get(it, headers).asJsoup() }

    override val hostBudgets: List<RateLimit> =
        listOf(RateLimit(PERMITS_PER_SECOND, 1.seconds), RateLimit(1, MIN_INTERVAL))

    // The English and the French sources share the cookies of the site, whose language decides that of a search. The
    // pace of the site holds its own host alone, as keiyoushi's rateLimitHost: its covers, served by img.wattpad.com,
    // go through this client too, as in Mihon, and would hold the pages behind them.
    override fun OkHttpClient.Builder.configureClient(): OkHttpClient.Builder {
        val host = baseUrl.toHttpUrl().host

        return cookieJar(LanguageCookieJar(network.cookieJar, languageId))
            .rateLimit(PERMITS_PER_SECOND, 1.seconds, MIN_INTERVAL) { it.host == host }
    }

    override suspend fun getPopularNovel(page: Int): NovelsPage = stories(page) { addListing(HOT, languageId) }

    override suspend fun getLatestUpdates(page: Int): NovelsPage = stories(page) { addListing(NEW, languageId) }

    override suspend fun getSearchNovelList(page: Int, query: String, filters: FilterList): NovelsPage =
        stories(page) { addSearch(query, filters, languageId) }

    // The address of a part, which the browser shows while reading and the site shares, opens its story, which the
    // page of the part names.
    override suspend fun getNovelByUrl(url: HttpUrl): SNovel? {
        val path = url.encodedPath
        val id = storyIdOf(path) ?: partIdIn(path)?.let { part ->
            client.get("$baseUrl/$part", headers).asJsoup().storyIdOfPart(part)
        }

        return id?.let { story(it, withParts = false).toSNovel(STORY_PATH + it) }
    }

    // A story comes with all its parts in one answer, so the details and the chapters cost one request together.
    override suspend fun getNovelUpdate(
        novel: SNovel,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SNovelUpdate {
        if (!fetchDetails && !fetchChapters) return SNovelUpdate(novel, chapters)

        val id = requireNotNull(storyIdOf(novel.url)) { "${novel.url} is no story of Wattpad" }
        val story = story(id, withParts = fetchChapters)

        return SNovelUpdate(
            novel = if (fetchDetails) story.toSNovel(novel.url) else novel,
            chapters = if (fetchChapters) story.chapters() else chapters,
        )
    }

    override suspend fun getChapterText(chapter: SChapter): String {
        val url = getChapterUrl(chapter)
        val first = client.get(url, headers).asJsoup()

        if (first.isPaywalled()) throw ChapterTextException.Locked(url)

        if (!first.hasPartBody()) throw ChapterTextException.Missing(url)

        val later = partReader.laterParagraphs(first, partIdOf(chapter.url))

        return bodyReader.read(first.withPages(later), url)
    }

    override fun getFilterList(data: JsonElement?): FilterList = wattpadFilters()

    private suspend fun stories(page: Int, parameters: HttpUrl.Builder.() -> Unit): NovelsPage {
        val offset = (page - 1) * PAGE_SIZE
        val url = api("stories").newBuilder()
            .apply(parameters)
            .addQueryParameter("limit", PAGE_SIZE.toString())
            .addQueryParameter("offset", offset.toString())
            .addQueryParameter("fields", LISTED_FIELDS)
            .build()
        val result = client.get(url, headers).parseAs<StoryPage>(wattpadJson)
        val stories = result.stories.filter { it.id.isNotBlank() }.distinctBy { it.id }
        val more = result.nextUrl != null && stories.isNotEmpty() && offset + PAGE_SIZE < MAX_OFFSET

        return NovelsPage(stories.map { it.toSNovel() }, hasNextPage = more)
    }

    private suspend fun story(id: String, withParts: Boolean): Story {
        val fields = if (withParts) "$STORY_FIELDS,$PART_FIELDS" else STORY_FIELDS
        val url = api("stories", id).newBuilder().addQueryParameter("fields", fields).build()

        return client.get(url, headers).parseAs<Story>(wattpadJson)
    }
}

private fun WattpadSource.api(vararg segments: String): HttpUrl = baseUrl.toHttpUrl().newBuilder()
    .addPathSegments("api/v3").apply { segments.forEach { addPathSegment(it) } }.build()
