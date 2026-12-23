package com.novelrealm.mobile.core.data.source.readnovelfull

import com.novelrealm.mobile.core.data.source.behaviour.isLocked
import com.novelrealm.mobile.core.data.source.catalogue.ChapterTextException
import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.http.get
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.novel.SNovelUpdate
import com.novelrealm.mobile.core.data.source.online.asJsoup
import com.novelrealm.mobile.core.data.source.text.ChapterBodyReader
import com.novelrealm.mobile.core.data.source.text.ChapterTextRules
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.data.source.theme.KeiSource
import com.novelrealm.mobile.core.data.source.theme.mergeJson
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

private const val NOVEL_ID = "novelId"
private const val CONTENT = "content"

/** The header the site's own script sends for the chapter archive. */
private const val REQUESTED_WITH = "X-Requested-With"
private const val XML_HTTP_REQUEST = "XMLHttpRequest"

/** Where the sites of the template put the text of a chapter. */
private val TEMPLATE_TEXT = ChapterTextRules(bodySelectors = listOf("#chr-content", "#chapter-content", ".txt"))

private val rulesJson = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
    coerceInputValues = true
}

/**
 * What every site of the readnovelfull template reads alike, as keiyoushi's MadaraBase holds what every site of Madara
 * reads: a novel at an address of the site, its page with its details and the id the chapter archive takes, every
 * chapter in the fragment of `ajax/chapter-archive`, and the text of a chapter in `#chr-content`, where
 * `overrides.content` of the site file changes [textRules]. Its hooks are protected and open, as those of the engines
 * of the themes, so that the class of a site overrides only what its site does differently.
 */
abstract class ReadNovelFullBase(site: SiteDefinition, network: OkHttpClient, filterCache: FilterDataCache) :
    KeiSource(site, network, filterCache) {

    /** The fragment of every chapter of a novel, which takes the id of the novel. */
    protected open val chapterArchivePath: String = "/ajax/chapter-archive"

    /** Where the text of a chapter is and what is taken out of it, before the site file changes them. */
    protected open val textRules: ChapterTextRules = TEMPLATE_TEXT

    /** How the pages of the site read, where they differ from the template. */
    protected open val pages: ReadNovelFullPages = ReadNovelFullPages()

    private val bodyReader by lazy {
        ChapterBodyReader(textRules.mergedWith(site.overrides[CONTENT] as? JsonObject))
    }

    /** The address of the novel [url] leads to, without the domain, or null when it leads to none. */
    protected abstract fun novelPathOf(url: HttpUrl): String?

    /** The id the chapter archive takes for [novel] when its address holds it, or null to read it from its page. */
    protected open fun novelIdOf(novel: SNovel): String? = null

    override suspend fun getNovelByUrl(url: HttpUrl): SNovel? {
        val path = novelPathOf(url) ?: return null

        return novelDetailsParse(novelPageAt((baseUrl + path).toHttpUrl()), path)
    }

    // The page of a novel gives its id, which the chapter archive takes, unless its address holds it already.
    override suspend fun getNovelUpdate(
        novel: SNovel,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SNovelUpdate {
        val knownId = novelIdOf(novel)
        val readsSheet = fetchDetails || fetchChapters && knownId == null
        val sheet = if (readsSheet) novelPageAt(getNovelUrl(novel).toHttpUrl()) else null
        val id = sheet?.let(pages::novelIdOf) ?: knownId
        val details = if (fetchDetails && sheet != null) novelDetailsParse(sheet, novel.url) else novel

        return SNovelUpdate(details) { if (fetchChapters) chapterList(novel, id, details.title) else chapters }
    }

    override suspend fun getChapterText(chapter: SChapter): String {
        val url = getChapterUrl(chapter)

        if (chapter.isLocked) throw ChapterTextException.Locked(url)

        val page = chapterPageAt(url)

        if (pages.isLockedPage(page)) throw ChapterTextException.Locked(url)

        return chapterTextParse(page, url)
    }

    /** The page of the novel at [url], an address of the site. */
    protected open suspend fun novelPageAt(url: HttpUrl): Document = client.page(url, headers)

    /** The novel of [document], its page, kept at [url], keiyoushi's `mangaDetailsParse`. */
    protected open fun novelDetailsParse(document: Document, url: String): SNovel = pages.details(document, url)

    /** The chapter of [element], a link of the archive of the novel [novelTitle], keiyoushi's `chapterFromElement`. */
    protected open fun chapterFromElement(element: Element, novelTitle: String): SChapter? =
        pages.chapterOf(element, novelTitle)

    /** The page of the chapter at [url]. */
    protected open suspend fun chapterPageAt(url: String): Document = client.page(url.toHttpUrl(), headers)

    /** The text of the chapter at [url] in [document], its page, where [textRules] says. */
    protected open fun chapterTextParse(document: Document, url: String): String = bodyReader.read(document, url)

    private suspend fun chapterList(novel: SNovel, id: String?, novelTitle: String): List<SChapter> {
        val novelId = id ?: throw PageChangedException(getNovelUrl(novel), "novel id")
        val url = (baseUrl + chapterArchivePath).toHttpUrl().newBuilder().addQueryParameter(NOVEL_ID, novelId).build()
        val archive = client.page(url, headers.newBuilder().set(REQUESTED_WITH, XML_HTTP_REQUEST).build())

        return pages.chapters(archive, novelTitle, ::chapterFromElement)
    }
}

/** The page at [url], asked with [headers]. */
internal suspend fun OkHttpClient.page(url: HttpUrl, headers: Headers): Document = get(url, headers).asJsoup()

/** These rules with [changes], `overrides.content` of a site file, merged on top; these rules alone without them. */
private fun ChapterTextRules.mergedWith(changes: JsonObject?): ChapterTextRules {
    if (changes == null) return this

    val defaults = rulesJson.encodeToJsonElement(ChapterTextRules.serializer(), this).jsonObject

    return rulesJson.decodeFromJsonElement(ChapterTextRules.serializer(), mergeJson(defaults, changes))
}
