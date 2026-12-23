// Copyright 2015 Javier Tomás
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from keiyoushi/extensions-source at f8ef75b4,
// lib-multisrc/madara/src/eu/kanade/tachiyomi/multisrc/madara/MadaraBase.kt.
// Modified for Novel Realm: built from the theme file of Madara and the file of a site, a site with code of its own
// subclassing it as in keiyoushi; novels keyed by their path, their post id kept to find them once their path
// changed; the text of a chapter, read by the body selectors and cleaned, in place of its images; the chapter list,
// the protector, the view count and the reading of the pages in classes of their own. Left out: the related novels,
// the WebView render of the chapter pages, and the WebShield and reader-check interceptors, which no novel site of
// the index needs yet.
package com.novelrealm.mobile.core.data.source.madara

import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.data.source.http.failure
import com.novelrealm.mobile.core.data.source.http.get
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.novel.SNovelUpdate
import com.novelrealm.mobile.core.data.source.online.asJsoup
import com.novelrealm.mobile.core.data.source.theme.ChapterDateReader
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.data.source.theme.ThemeSettings
import com.novelrealm.mobile.core.data.source.theme.ThemeSource
import com.novelrealm.mobile.core.data.source.wpmanga.ChapterListQuery
import com.novelrealm.mobile.core.data.source.wpmanga.ChapterMode
import com.novelrealm.mobile.core.data.source.wpmanga.WpMangaChapterList
import com.novelrealm.mobile.core.data.source.wpmanga.WpMangaChapterRows
import com.novelrealm.mobile.core.data.source.wpmanga.chapterPage
import com.novelrealm.mobile.core.data.source.wpmanga.postIdOf
import com.novelrealm.mobile.core.data.source.wpmanga.postUrl
import com.novelrealm.mobile.core.data.source.wpmanga.sendViewCount
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

private val BY_POST_ID = setOf(ChapterMode.ADMIN_AJAX, ChapterMode.ADMIN_AJAX_GET_CHAPTERS)

/**
 * The base of the sources of WordPress sites running the Madara theme and its WP Manga plugin: the page of a novel,
 * its chapters and their text, the same whether the catalogue comes from `admin-ajax.php`, as [Madara] reads it, or
 * from the archive pages, as [MadaraNoAjax] does. Each value a keiyoushi site overrides comes from [themeSettings];
 * a site with code of its own extends [Madara] or [MadaraNoAjax] and overrides the hooks of keiyoushi's MadaraBase,
 * a card of the archive, a row of the chapter list, the page of a novel or the text of a chapter.
 */
abstract class MadaraBase(
    themeSettings: ThemeSettings,
    network: OkHttpClient,
    filterCache: FilterDataCache,
) : ThemeSource<MadaraSettings>(themeSettings, network, filterCache, MadaraSettings.serializer()) {

    protected val pages = MadaraPages(settings, vocabulary)

    private val chapterRows =
        WpMangaChapterRows(settings.chapters, ChapterDateReader(settings.chapters.date, vocabulary.relativeDates))

    @Volatile
    private var homeArchivePath: String? = null

    /** The headers of the requests a page script sends. */
    protected val xhrHeaders: Headers by lazy { headersBuilder().set("X-Requested-With", "XMLHttpRequest").build() }

    override val supportsLatest: Boolean get() = settings.catalogue.latest

    override val supportsFilterFetching: Boolean
        get() = settings.catalogue.filters.enabled && settings.catalogue.filters.fetchGenres

    override suspend fun fetchFilterData(): JsonElement =
        siteGenresOf(client.get("$baseUrl${archivePath()}", headers).asJsoup(), settings).toJson()

    override suspend fun getNovelUpdate(
        novel: SNovel,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SNovelUpdate {
        // Only these modes ask by the post id alone: the others ask at the address of the novel, which may have changed
        val withoutPage = novel.postId != null && settings.chapters.mode in BY_POST_ID
        val document = if (fetchChapters && !withoutPage) detailsDocument(novel) else null

        return SNovelUpdate(
            novel = {
                if (fetchDetails) {
                    val details = novelDetailsParse(document ?: detailsDocument(novel)).copy(url = novel.url)

                    details.copy(memo = JsonObject(novel.memo + details.memo))
                } else {
                    novel
                }
            },
            chapters = { if (fetchChapters) chapterList(novel, document) else chapters },
        )
    }

    // A chapter page carries the post id of its novel; another page, such as a genre, has no novel title.
    override suspend fun novelPageAt(url: HttpUrl): Document? {
        val page = client.get(url, headers).asJsoup()
        val document = if (page.body().hasClass("reading-manga")) {
            postIdOf(page)?.let { client.get(postUrl(baseUrl, it), headers).asJsoup() }
        } else {
            page
        }

        return document?.takeIf { pages.titleOf(it) != null }
    }

    override fun novelDetailsParse(document: Document): SNovel = pages.details(document)

    override suspend fun chapterPageAt(url: String): Document {
        val document = client.chapterPage(url, headers, settings.chapterPage)

        if (settings.site.sendViewCount) client.sendViewCount(document, baseUrl, headers)

        return document
    }

    /** The novel of [element], a card of a listing, keiyoushi's `archiveManga`. */
    protected open fun novelFromElement(element: Element): SNovel? = pages.card(element)

    /** The chapter of [element], a row of the chapter list, keiyoushi's `chapterFromElement`. */
    protected open fun chapterFromElement(element: Element): SChapter? = chapterRows.chapterOf(element)

    /** The path of the archive of the novels, read from a card of the home page when the site says so. */
    protected suspend fun archivePath(): String {
        if (!settings.site.archivePathFromHome) return "/${settings.site.contentPath}/"

        return homeArchivePath ?: client.get(baseUrl, headers).asJsoup()
            .select(settings.catalogue.itemSelector)
            .firstNotNullOfOrNull { it.selectFirst(settings.catalogue.itemLinkSelector)?.absUrl("href") }
            ?.takeIf(String::isNotBlank)
            ?.let { "/${it.toHttpUrl().pathSegments.first()}/" }
            ?.also { homeArchivePath = it }
            ?: "/${settings.site.contentPath}/"
    }

    // A novel whose path changed is found again by its post id, to which WordPress redirects.
    private suspend fun detailsDocument(novel: SNovel): Document {
        val requested = (baseUrl + novel.url).toHttpUrl()
        val response = client.get(requested, headers, ensureSuccess = false)
        val moved = !response.isSuccessful || response.request.url != requested
        val page = if (response.isSuccessful) response.asJsoup() else null.also { response.close() }
        val postId = (novel.postId ?: page?.let(::postIdOf))?.takeIf { settings.site.usesPostId }

        val document = if (page != null && (!moved || postId == null)) {
            page
        } else {
            val id = postId ?: throw response.failure()

            client.get(postUrl(baseUrl, id), headers).asJsoup()
        }

        if (settings.site.sendViewCount) client.sendViewCount(document, baseUrl, headers)

        return document
    }

    // A page that should list the chapters but is no novel page, such as a login wall answered with a 200, is a page
    // the theme no longer reads, never a novel without chapters.
    private suspend fun chapterList(novel: SNovel, document: Document?): List<SChapter> {
        if (document != null && pages.titleOf(document) == null) {
            throw PageChangedException(document.location(), "novel title")
        }

        val query = ChapterListQuery(
            novelPath = document?.let(::pathOf) ?: novel.url,
            postId = novel.postId ?: document?.let(::postIdOf),
            novelPage = document,
        )

        val list = WpMangaChapterList(client, baseUrl, xhrHeaders, settings.chapters.pageParam)

        return list.fetch(settings.chapters.mode, query) { rows -> chapterRows.parse(rows, ::chapterFromElement) }
    }
}
