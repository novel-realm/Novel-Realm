package com.novelrealm.mobile.core.data.source.archiveofourown

import com.novelrealm.mobile.core.data.source.catalogue.ChapterTextException
import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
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
import com.novelrealm.mobile.core.data.source.text.CleanupRules
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.data.source.theme.KeiSource
import com.novelrealm.mobile.core.sitenetwork.ratelimit.RateLimit
import com.novelrealm.mobile.core.sitenetwork.sites.SiteRateLimitedException
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import org.jsoup.nodes.Document

/** The site pauses an address that sends requests too fast, so the source stays well below that pace. */
private val REQUEST_INTERVAL = 2.seconds

/** Skips the notice the site shows before a work rated Mature or Explicit, or not rated. */
private const val VIEW_ADULT = "view_adult"

/** Where the site sends a guest who asks for a work its author shows to the members of the site alone. */
private const val SIGN_IN_PATH = "/users/login"

/** The notice before a work for adults, should the site show it despite [VIEW_ADULT]. */
private const val ADULT_NOTICE = "could have adult content"

/** The bare page the site answers when it pauses an address, which may come with HTTP 200 rather than a 429. */
private const val RETRY_LATER = "Retry later"

/** The hosts the site answers on, as its own pages list them: a link shared from any of them opens its work. */
private val SITE_HOSTS = setOf(
    "archiveofourown.org", "www.archiveofourown.org", "secure.archiveofourown.org", "insecure.archiveofourown.org",
    "archiveofourown.com", "www.archiveofourown.com", "archiveofourown.net", "www.archiveofourown.net",
    "archiveofourown.gay", "ao3.org", "www.ao3.org", "archive.transformativeworks.org",
)

/** A chapter by its id alone, which the site shows in place rather than under the path of its work. */
private val SHORT_CHAPTER_PATH = Regex("""^/chapters/\d+""")

// Short chapters are common here, a drabble or a note between two parts, and the site serves a notice or an error
// without `#chapters`, so any text there is the chapter. Its classes are those of its author, styled by the skin of the
// work, which the reader does not apply: a class the skin hides is the version of a message for another screen or a
// translation shown on hover, never a decoy, and the site has no advertising or watermark to take out.
private val CHAPTER_TEXT = ChapterTextRules(
    bodySelectors = listOf("#chapters div.userstuff"),
    minimumTextLength = 1,
    cleanup = CleanupRules().let { defaults ->
        defaults.copy(
            removeElements = defaults.removeElements + ".landmark",
            removeAds = emptyList(),
            watermarks = emptyList(),
            hiddenInlineStyles = false,
            hiddenByPageStyles = false,
        )
    },
)

/** archiveofourown.org, a source per language: the language of its site file filters every search of the site. */
class ArchiveOfOurOwnSource(site: SiteDefinition, network: OkHttpClient, filterCache: FilterDataCache) :
    KeiSource(site, network, filterCache) {

    private val bodyReader = ChapterBodyReader(CHAPTER_TEXT)

    override val hostBudgets: List<RateLimit> = listOf(RateLimit(1, REQUEST_INTERVAL))

    // The pace of the site holds its own hosts alone, as keiyoushi's rateLimitHost: an image a work links to, on any
    // host, goes through this client too, as in Mihon, and would hold the pages behind it.
    override fun OkHttpClient.Builder.configureClient(): OkHttpClient.Builder {
        val host = baseUrl.toHttpUrl().host

        return rateLimit(1, REQUEST_INTERVAL) { it.host == host || it.host in SITE_HOSTS }
    }

    override suspend fun getPopularNovel(page: Int): NovelsPage = works(search(page).addSort(POPULAR_SORT))

    override suspend fun getLatestUpdates(page: Int): NovelsPage = works(search(page).addSort(LATEST_SORT))

    override suspend fun getSearchNovelList(page: Int, query: String, filters: FilterList): NovelsPage =
        works(search(page).addSearch(query, filters))

    override val addresses: List<String> get() = super.addresses + SITE_HOSTS.map { "https://$it" }

    override suspend fun getNovelByUrl(url: HttpUrl): SNovel? {
        val path = url.encodedPath
        val work = workPathOf(path) ?: SHORT_CHAPTER_PATH.find(path)?.let { workOfChapter(it.value) }

        return work?.let { details(it) }
    }

    override suspend fun getNovelUpdate(
        novel: SNovel,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SNovelUpdate = SNovelUpdate(
        novel = { if (fetchDetails) details(novel.url) else novel },
        chapters = { if (fetchChapters) chapterList(novel.url) else chapters },
    )

    override suspend fun getChapterText(chapter: SChapter): String {
        val url = getChapterUrl(chapter)

        return bodyReader.read(workPage(url), url)
    }

    override fun getFilterList(data: JsonElement?): FilterList = archiveOfOurOwnFilters()

    private suspend fun workOfChapter(chapter: String): String {
        val document = page("$baseUrl$chapter".withViewAdult())

        return document.select("ul.work.navigation a[href]").firstNotNullOfOrNull { workPathOf(it.attr("href")) }
            ?: throw PageChangedException(document.location(), "work of the chapter")
    }
}

private fun ArchiveOfOurOwnSource.search(page: Int): HttpUrl.Builder = baseUrl.toHttpUrl().newBuilder()
    .addPathSegments("works/search")
    .addQueryParameter("commit", "Search")
    .addQueryParameter("page", page.toString())
    .addQueryParameter("work_search[language_id]", lang)

private suspend fun ArchiveOfOurOwnSource.works(search: HttpUrl.Builder): NovelsPage = worksOf(page(search.build()))

// The page of a work of several chapters redirects to that of its first chapter, which holds the same details.
private suspend fun ArchiveOfOurOwnSource.details(work: String): SNovel = workOf(workPage(baseUrl + work), work)

private suspend fun ArchiveOfOurOwnSource.chapterList(work: String): List<SChapter> =
    chaptersOf(page("$baseUrl$work/navigate".withViewAdult()), work)

private suspend fun ArchiveOfOurOwnSource.workPage(url: String): Document {
    val document = page(url.withViewAdult())

    if (document.isAdultNotice()) throw ChapterTextException.Locked(url)

    return document
}

private suspend fun ArchiveOfOurOwnSource.page(url: HttpUrl): Document {
    val document = client.get(url, headers).asJsoup()

    if (document.isSignIn()) throw ChapterTextException.Locked(url.toString())

    if (document.isRetryLater()) throw SiteRateLimitedException(url.toString(), retryAfter = null)

    return document
}

private fun String.withViewAdult(): HttpUrl = toHttpUrl().newBuilder().setQueryParameter(VIEW_ADULT, "true").build()

private fun Document.isSignIn(): Boolean =
    location().toHttpUrlOrNull()?.encodedPath?.startsWith(SIGN_IN_PATH) == true || selectFirst("#signin") != null

private fun Document.isRetryLater(): Boolean = selectFirst("#main") == null && RETRY_LATER in text()

private fun Document.isAdultNotice(): Boolean =
    selectFirst("#chapters") == null && selectFirst("#main")?.text().orEmpty().contains(ADULT_NOTICE)
