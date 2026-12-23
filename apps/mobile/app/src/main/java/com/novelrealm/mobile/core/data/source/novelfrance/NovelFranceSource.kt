package com.novelrealm.mobile.core.data.source.novelfrance

import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.http.get
import com.novelrealm.mobile.core.data.source.http.parseAs
import com.novelrealm.mobile.core.data.source.http.rateLimit
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.novel.SNovelUpdate
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.data.source.theme.KeiSource
import com.novelrealm.mobile.core.sitenetwork.ratelimit.RateLimit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

internal const val NOVEL_PATH = "/novel/"
internal const val PERMITS_PER_SECOND = 3
private const val RANKING_SIZE = 20
private const val SEARCH_SIZE = 24
private const val LATEST_SIZE = 20

internal val novelFranceJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

/** The French catalogue, including translations and original works, through the JSON requests of novelfrance.fr. */
class NovelFranceSource(site: SiteDefinition, network: OkHttpClient, filterCache: FilterDataCache) :
    KeiSource(site, network, filterCache) {

    private val origin = baseUrl.toHttpUrl()

    override val hostBudgets = listOf(RateLimit(PERMITS_PER_SECOND, 1.seconds))

    override fun OkHttpClient.Builder.configureClient(): OkHttpClient.Builder =
        rateLimit(PERMITS_PER_SECOND, 1.seconds) { it.host == origin.host }

    override suspend fun getPopularNovel(page: Int): NovelsPage {
        val url = api("rankings", "all-time").page(page, RANKING_SIZE).build()

        return client.get(url, headers).parseAs<NovelFranceResults>(novelFranceJson)
            .page(origin, page * RANKING_SIZE)
    }

    override suspend fun getLatestUpdates(page: Int): NovelsPage {
        val url = api("chapters", "latest-home").newBuilder()
            .addQueryParameter("limit", LATEST_SIZE.toString())
            .addQueryParameter("offset", ((page - 1) * LATEST_SIZE).toString())
            .build()
        val updates = client.get(url, headers).parseAs<NovelFranceUpdates>(novelFranceJson)

        return NovelsPage(updates.data.map { it.toNovel(origin) }, updates.hasMore)
    }

    override suspend fun getSearchNovelList(page: Int, query: String, filters: FilterList): NovelsPage {
        val url = api("search").page(page, SEARCH_SIZE).addSearch(query, filters).build()

        return client.get(url, headers).parseAs<NovelFranceResults>(novelFranceJson)
            .page(origin, page * SEARCH_SIZE)
    }

    override suspend fun getNovelByUrl(url: HttpUrl): SNovel? {
        val slug = url.pathSegments.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null

        return if (url.encodedPath.startsWith(NOVEL_PATH)) details(slug) else null
    }

    override suspend fun getNovelUpdate(
        novel: SNovel,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SNovelUpdate = SNovelUpdate(
        novel = { if (fetchDetails) details(novel.slug()) else novel },
        chapters = {
            if (fetchChapters) getChapterPages(novel).toList().flatten().distinctBy(SChapter::url) else chapters
        },
    )

    override fun getChapterPages(novel: SNovel): Flow<List<SChapter>> = chapterPages(novel.slug())

    override suspend fun getChapterText(chapter: SChapter): String = chapterText(chapter)

    override val supportsFilterFetching: Boolean get() = true

    override suspend fun fetchFilterData(): JsonElement =
        client.get(api("genres"), headers).parseAs<JsonElement>(novelFranceJson)

    override fun getFilterList(data: JsonElement?): FilterList = novelFranceFilters(data)

    private suspend fun details(slug: String): SNovel =
        client.get(api("novels", slug), headers).parseAs<NovelFranceBook>(novelFranceJson)
            .toNovel(origin, initialized = true)
}

internal fun NovelFranceSource.api(vararg segments: String): HttpUrl =
    baseUrl.toHttpUrl().newBuilder().addPathSegment("api").apply { segments.forEach { addPathSegment(it) } }.build()

private fun SNovel.slug(): String = url.removePrefix(NOVEL_PATH).substringBefore('/')

private fun HttpUrl.page(page: Int, size: Int): HttpUrl.Builder = newBuilder()
    .addQueryParameter("skip", ((page - 1) * size).toString())
    .addQueryParameter("take", size.toString())
