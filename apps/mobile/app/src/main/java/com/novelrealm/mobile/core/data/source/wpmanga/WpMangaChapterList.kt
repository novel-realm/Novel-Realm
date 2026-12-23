// Copyright 2015 Javier Tomás
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from keiyoushi/extensions-source at f8ef75b4,
// lib-multisrc/madara/src/eu/kanade/tachiyomi/multisrc/madara/MadaraBase.kt: ChapterMode, fetchChapters and the
// fetches of each mode, and Models.kt: GetChaptersResponse.
// Modified for Novel Realm: a class of its own, the mode read from the theme and site files, a missing post id or a
// refusal of the site failing as a SiteException, which a screen can act on, and the paginated mode bounded.
package com.novelrealm.mobile.core.data.source.wpmanga

import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.data.source.http.failure
import com.novelrealm.mobile.core.data.source.http.parseAs
import com.novelrealm.mobile.core.data.source.http.post
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.online.asJsoup
import com.novelrealm.mobile.core.sitenetwork.sites.SiteException
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import org.jsoup.nodes.Document

private val chapterJson = Json { ignoreUnknownKeys = true }

/** The most pages of chapters the paginated mode reads. */
private const val MAX_CHAPTER_PAGES = 500

/** Where WP Manga lists the chapters of a novel, `chapters.mode` in a theme or site file. */
@Serializable
enum class ChapterMode {
    /** In the page of the novel itself, keiyoushi's `MangaPage`. */
    @SerialName("page")
    PAGE,

    /** `POST <novel>/ajax/chapters/`, WP Manga 1.7 and later, keiyoushi's `MangaAjax`. */
    @SerialName("ajaxPost")
    AJAX,

    /** The same, a page at a time with `?t=1`, `?t=2`..., keiyoushi's `MangaAjaxPaginated`. */
    @SerialName("ajaxPostPaginated")
    AJAX_PAGINATED,

    /** `POST /wp-admin/admin-ajax.php` with `action=manga_get_chapters`, older WP Manga, keiyoushi's `AdminAjax`. */
    @SerialName("adminAjax")
    ADMIN_AJAX,

    /** `POST /wp-admin/admin-ajax.php` with `action=wp-manga-get-chapters`, answered in JSON. */
    @SerialName("adminAjaxGetChapters")
    ADMIN_AJAX_GET_CHAPTERS,

    /** `POST /index.php` with `maction=get_chapters`, keiyoushi's `MangaAjaxQuery`. */
    @SerialName("indexPhp")
    AJAX_QUERY,
}

/** The novel whose chapters are listed: its path, its WordPress post id when known, and its page when fetched. */
data class ChapterListQuery(val novelPath: String, val postId: String?, val novelPage: Document?)

/**
 * Fetches the chapter rows of a novel from a site of WP Manga at [baseUrl] in the mode it uses, with [xhrHeaders],
 * those of a request a page script sends; [pageParam] names the page of the paginated mode.
 */
class WpMangaChapterList(
    private val client: OkHttpClient,
    private val baseUrl: String,
    private val xhrHeaders: Headers,
    private val pageParam: String,
) {
    /** The chapters of [query] in [mode], each document of rows read by [parse]. */
    suspend fun fetch(
        mode: ChapterMode,
        query: ChapterListQuery,
        parse: (Document) -> List<SChapter>,
    ): List<SChapter> = when (mode) {
        ChapterMode.PAGE -> parse(requireNotNull(query.novelPage) { "The page of the novel lists its chapters" })
        ChapterMode.AJAX -> parse(postRows(ajaxUrl(query.novelPath), FormBody.Builder().build()))
        ChapterMode.AJAX_PAGINATED -> paginated(query.novelPath, parse)
        ChapterMode.ADMIN_AJAX -> parse(postRows(adminAjax(), adminAjaxBody(query)))
        ChapterMode.ADMIN_AJAX_GET_CHAPTERS -> parse(getChapters(query))
        ChapterMode.AJAX_QUERY -> parse(postRows("$baseUrl/index.php", ajaxQueryBody(query.novelPath)))
    }

    private suspend fun postRows(url: String, body: RequestBody): Document =
        client.post(url.toHttpUrl(), xhrHeaders, body).asJsoup()

    private suspend fun getChapters(query: ChapterListQuery): Document {
        val body = FormBody.Builder()
            .add("action", "wp-manga-get-chapters")
            .add("manga_id", postIdOf(query))
            .add("offset", "0")
            .build()
        val data = client.post(adminAjax().toHttpUrl(), xhrHeaders, body).parseAs<GetChaptersResponse>(chapterJson).data
        val html = data.html ?: throw SiteException(baseUrl + query.novelPath, data.message ?: "No chapters")

        return html.asJsoup(baseUrl)
    }

    // The pages end with a 404, an empty page, or a page without a chapter the earlier pages did not list: a site that
    // ignores the page asked answers the same chapters, in any order. Past MAX_CHAPTER_PAGES, the list stops anyway.
    private suspend fun paginated(novelPath: String, parse: (Document) -> List<SChapter>): List<SChapter> {
        val chapters = LinkedHashMap<String, SChapter>()

        for (page in 1..MAX_CHAPTER_PAGES) {
            val rows = pageOfRows(novelPath, page)?.let(parse).orEmpty().filter { it.url !in chapters }

            if (rows.isEmpty()) break

            rows.associateByTo(chapters, SChapter::url)
        }

        return chapters.values.toList()
    }

    private suspend fun pageOfRows(novelPath: String, page: Int): Document? {
        val url = ajaxUrl(novelPath).toHttpUrl().newBuilder().addQueryParameter(pageParam, page.toString()).build()
        val response = client.post(url, xhrHeaders, FormBody.Builder().build(), ensureSuccess = false)

        return when {
            response.code == HTTP_NOT_FOUND -> null.also { response.close() }
            !response.isSuccessful -> throw response.failure().also { response.close() }
            else -> response.asJsoup()
        }
    }

    private fun adminAjaxBody(query: ChapterListQuery): RequestBody =
        FormBody.Builder().add("action", "manga_get_chapters").add("manga", postIdOf(query)).build()

    private fun ajaxQueryBody(novelPath: String): RequestBody = FormBody.Builder()
        .add("manga-core", novelPath.trimEnd('/').substringAfterLast('/'))
        .add("manga_ajax", "1")
        .add("maction", "get_chapters")
        .build()

    private fun postIdOf(query: ChapterListQuery): String =
        query.postId ?: throw PageChangedException(baseUrl + query.novelPath, "WordPress post id")

    private fun ajaxUrl(novelPath: String) = "$baseUrl${novelPath.trimEnd('/')}/ajax/chapters/"

    private fun adminAjax() = "$baseUrl/wp-admin/admin-ajax.php"
}

@Serializable
private class GetChaptersResponse(val data: GetChaptersData)

@Serializable
private class GetChaptersData(val html: String? = null, val message: String? = null)
