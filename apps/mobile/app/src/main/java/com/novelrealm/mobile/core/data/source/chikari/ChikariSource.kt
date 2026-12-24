package com.novelrealm.mobile.core.data.source.chikari

import com.novelrealm.mobile.core.data.source.catalogue.ChapterTextException
import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.http.get
import com.novelrealm.mobile.core.data.source.http.parseAs
import com.novelrealm.mobile.core.data.source.http.rateLimit
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.novel.SNovelUpdate
import com.novelrealm.mobile.core.data.source.text.readableChapterBody
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.data.source.theme.KeiSource
import com.novelrealm.mobile.core.sitenetwork.ratelimit.RateLimit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

/** As the site's own catalogue page. */
private const val SERIES_PAGE_SIZE = 36

/** The largest page `/api/novels/{slug}/chapters` serves. */
private const val CHAPTER_PAGE_SIZE = 500

/** Three requests a second at most, the pace keiyoushi gives most of the sites it limits. */
private const val PERMITS_PER_SECOND = 3

/**
 * The pages of a chapter list asked at once: as many as the pace lets leave in a second, so that it stays full, while
 * a chapter opened meanwhile waits behind these few rather than behind the whole list.
 */
private const val PAGES_IN_FLIGHT = PERMITS_PER_SECOND

private val chikariJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

/**
 * chikari.moe through the JSON API its own pages read: `/api/series` for the catalogue and the search, and
 * `/api/novels` for a novel, its chapters and their text. The text of a chapter is the body the site serves, as is,
 * byte for byte what the Novel Realm server stored when it ingested the same chapter, unless it carries markup.
 */
class ChikariSource(site: SiteDefinition, network: OkHttpClient, filterCache: FilterDataCache) :
    KeiSource(site, network, filterCache) {

    override val hostBudgets: List<RateLimit> = listOf(RateLimit(PERMITS_PER_SECOND, 1.seconds))

    // The pace of the site holds its own host alone, as keiyoushi's rateLimitHost: the covers of its novels, served by
    // another host, go through this client too, as in Mihon, and would hold the pages behind them.
    override fun OkHttpClient.Builder.configureClient(): OkHttpClient.Builder {
        val host = baseUrl.toHttpUrl().host

        return rateLimit(PERMITS_PER_SECOND, 1.seconds) { it.host == host }
    }

    override suspend fun getPopularNovel(page: Int): NovelsPage = series(page) { addQueryParameter("sort", "popular") }

    override suspend fun getLatestUpdates(page: Int): NovelsPage = series(page) { addQueryParameter("sort", "updated") }

    override suspend fun getSearchNovelList(page: Int, query: String, filters: FilterList): NovelsPage =
        series(page) { addSearch(query, filters) }

    // The address of a chapter holds that of its novel.
    override suspend fun getNovelByUrl(url: HttpUrl): SNovel? {
        val slug = url.pathSegments.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null

        return if (url.encodedPath.startsWith(NOVEL_PATH)) details(slug, NOVEL_PATH + slug) else null
    }

    override suspend fun getNovelUpdate(
        novel: SNovel,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SNovelUpdate {
        val slug = slugOf(novel.url)

        return SNovelUpdate(
            novel = {
                if (fetchDetails) details(slug, novel.url) else novel
            },
            chapters = {
                if (fetchChapters) chapterPages(slug).toList().flatten().distinctBy(SChapter::url) else chapters
            },
        )
    }

    override fun getChapterPages(novel: SNovel): Flow<List<SChapter>> = chapterPages(slugOf(novel.url))

    override suspend fun getChapterText(chapter: SChapter): String {
        val slug = slugOf(chapter.url)
        val number = chapter.url.substringAfterLast('/')
        val url = api("novels", slug, "chapters", number, "read")
        val text = client.get(url, headers).parseAs<ChapterText>(chikariJson)

        return when {
            text.locked -> throw ChapterTextException.Locked(getChapterUrl(chapter))
            text.body.isBlank() -> throw ChapterTextException.Missing(getChapterUrl(chapter))
            else -> readableChapterBody(text.body)
        }
    }

    override val supportsFilterFetching: Boolean get() = true

    override suspend fun fetchFilterData(): JsonElement {
        val url = api("genres").newBuilder().addQueryParameter("novels", "true").build()

        return client.get(url, headers).parseAs<JsonElement>(chikariJson)
    }

    override fun getFilterList(data: JsonElement?): FilterList {
        val genres = data?.let { chikariJson.decodeFromJsonElement(ListSerializer(Genre.serializer()), it) }

        return chikariFilters(genres.orEmpty())
    }

    private suspend fun series(page: Int, parameters: HttpUrl.Builder.() -> Unit): NovelsPage {
        val offset = (page - 1) * SERIES_PAGE_SIZE
        val url = api("series").newBuilder()
            .addQueryParameter("type", "novel")
            .addQueryParameter("offset", offset.toString())
            .addQueryParameter("limit", SERIES_PAGE_SIZE.toString())
            .apply(parameters)
            .build()
        val result = client.get(url, headers).parseAs<SeriesPage>(chikariJson)

        return NovelsPage(result.items.map { it.toSNovel() }, hasNextPage = offset + result.items.size < result.total)
    }
}

private suspend fun ChikariSource.details(slug: String, url: String): SNovel =
    client.get(api("novels", slug), headers).parseAs<NovelDetail>(chikariJson).toSNovel(url)

// The site lists the newest chapter first. The first page tells the pages left, by its total and by the chapters it
// holds: should the site come to serve fewer than asked, none would be lost between two pages. They are asked at once
// in order; each is given as soon as those before it are, and the first that fails ends the list with its error.
// Started undispatched, each page joins the queue of the gate in its order, whatever the dispatcher. A chapter
// released meanwhile pushes the oldest past the pages planned: the total of the last answer tells those left.
private fun ChikariSource.chapterPages(slug: String): Flow<List<SChapter>> = flow {
    val list = ChikariChapterList(slug)
    var last = chapterPage(slug, offset = 0)

    emit(list.page(last.items))

    val pageSize = last.items.size.coerceAtLeast(1)
    val pageCount = (last.total + pageSize - 1) / pageSize

    supervisorScope {
        val gate = Semaphore(PAGES_IN_FLIGHT)
        val later = (1 until pageCount).map { index ->
            async(start = CoroutineStart.UNDISPATCHED) {
                gate.withPermit {
                    // A page stopped gives its place to the next one, which may not know yet that the list stopped
                    this@supervisorScope.ensureActive()
                    chapterPage(slug, offset = index * pageSize)
                }
            }
        }

        later.forEach { page ->
            last = page.await()
            emit(list.page(last.items))
        }
    }

    var offset = pageCount * pageSize

    while (offset < last.total) {
        last = chapterPage(slug, offset)
        emit(list.page(last.items))
        offset += pageSize
    }

    emit(list.end())
}

/** A page of the list. An empty one before the total would drop the chapters it stands for, so it fails the list. */
private suspend fun ChikariSource.chapterPage(slug: String, offset: Int): ChapterPage {
    val url = api("novels", slug, "chapters").newBuilder()
        .addQueryParameter("offset", offset.toString())
        .addQueryParameter("limit", CHAPTER_PAGE_SIZE.toString())
        .build()

    val page = client.get(url, headers).parseAs<ChapterPage>(chikariJson)

    if (page.items.isEmpty() && offset < page.total) throw PageChangedException(url.toString(), "chapter pagination")

    return page
}

private fun slugOf(url: String): String = url.removePrefix(NOVEL_PATH).substringBefore('/')

private fun ChikariSource.api(vararg segments: String): HttpUrl =
    baseUrl.toHttpUrl().newBuilder().addPathSegment("api").apply { segments.forEach { addPathSegment(it) } }.build()
