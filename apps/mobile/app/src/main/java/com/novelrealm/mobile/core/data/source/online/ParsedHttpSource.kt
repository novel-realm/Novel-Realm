// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, source-api/src/main/kotlin/eu/kanade/tachiyomi/source/online/
// ParsedHttpSource.kt, with the request functions of HttpSource.kt.
// Modified for Novel Realm: novels in place of manga, the text of a chapter in place of its pages, and the functions a
// source implements gathered in three interfaces, so public, which keep each type to a readable size.
package com.novelrealm.mobile.core.data.source.online

import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.http.call
import com.novelrealm.mobile.core.data.source.http.getRequest
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.novel.SNovelUpdate
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** The requests of a source that reads the HTML pages of its site; the first page is 1. */
interface SiteRequests {

    fun popularNovelRequest(page: Int): Request

    fun latestUpdatesRequest(page: Int): Request

    fun searchNovelRequest(page: Int, query: String, filters: FilterList): Request

    fun novelDetailsRequest(novel: SNovel): Request

    fun chapterListRequest(novel: SNovel): Request

    fun chapterTextRequest(chapter: SChapter): Request
}

/**
 * How the listing pages of a site read: the selector of each novel, the novel of one element, and the selector that
 * finds a next page, null when the site never has one.
 */
interface ListingParsing {

    fun popularNovelSelector(): String

    fun popularNovelFromElement(element: Element): SNovel

    fun popularNovelNextPageSelector(): String?

    fun latestUpdatesSelector(): String

    fun latestUpdatesFromElement(element: Element): SNovel

    fun latestUpdatesNextPageSelector(): String?

    fun searchNovelSelector(): String

    fun searchNovelFromElement(element: Element): SNovel

    fun searchNovelNextPageSelector(): String?
}

/** How the page of a novel and the page of a chapter read. */
interface NovelPageParsing {

    /** The details on the page of a novel; its address is the one the page was requested at. */
    fun novelDetailsParse(document: Document): SNovel

    fun chapterListSelector(): String

    fun chapterFromElement(element: Element): SChapter

    /** The text of a chapter, its paragraphs separated by line breaks. */
    fun chapterTextParse(document: Document): String
}

/** A source that reads the HTML pages of its site with jsoup, from the selectors it gives. */
abstract class ParsedHttpSource(network: OkHttpClient) :
    HttpSource(network), SiteRequests, ListingParsing, NovelPageParsing {

    override suspend fun getPopularNovel(page: Int): NovelsPage =
        fetchListing(popularNovelRequest(page), popularNovelSelector(), popularNovelNextPageSelector()) {
            popularNovelFromElement(it)
        }

    override suspend fun getLatestUpdates(page: Int): NovelsPage =
        fetchListing(latestUpdatesRequest(page), latestUpdatesSelector(), latestUpdatesNextPageSelector()) {
            latestUpdatesFromElement(it)
        }

    override suspend fun getSearchNovel(page: Int, query: String, filters: FilterList): NovelsPage =
        fetchListing(searchNovelRequest(page, query, filters), searchNovelSelector(), searchNovelNextPageSelector()) {
            searchNovelFromElement(it)
        }

    override suspend fun getNovelUpdate(
        novel: SNovel,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SNovelUpdate = SNovelUpdate(
        novel = {
            if (fetchDetails) {
                novelDetailsParse(fetchDocument(novelDetailsRequest(novel))).copy(url = novel.url, initialized = true)
            } else {
                novel
            }
        },
        chapters = {
            if (fetchChapters) {
                fetchDocument(chapterListRequest(novel)).select(chapterListSelector()).map { chapterFromElement(it) }
            } else {
                chapters
            }
        },
    )

    override suspend fun getChapterText(chapter: SChapter): String =
        chapterTextParse(fetchDocument(chapterTextRequest(chapter)))

    override fun novelDetailsRequest(novel: SNovel): Request = getRequest(baseUrl + novel.url, headers)

    override fun chapterListRequest(novel: SNovel): Request = getRequest(baseUrl + novel.url, headers)

    override fun chapterTextRequest(chapter: SChapter): Request = getRequest(baseUrl + chapter.url, headers)

    private suspend fun fetchDocument(request: Request): Document = client.call(request).asJsoup()

    private suspend fun fetchListing(
        request: Request,
        selector: String,
        nextPageSelector: String?,
        fromElement: (Element) -> SNovel,
    ): NovelsPage {
        val document = fetchDocument(request)
        val novels = document.select(selector).map(fromElement)
        val hasNextPage = nextPageSelector?.let { document.selectFirst(it) } != null

        return NovelsPage(novels, hasNextPage)
    }
}
