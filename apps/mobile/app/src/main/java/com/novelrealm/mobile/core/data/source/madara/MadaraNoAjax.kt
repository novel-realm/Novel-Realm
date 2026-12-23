// Copyright 2015 Javier Tomás
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from keiyoushi/extensions-source at f8ef75b4,
// lib-multisrc/madara/src/eu/kanade/tachiyomi/multisrc/madara/MadaraNoAjax.kt.
// Modified for Novel Realm: the parameters and selectors read from the theme and site files; a novel keyed by its
// path, so that the search reads every page of results and no longer looks for the post id of each card in the RSS
// feed or the headers of its page. Left out: the related novels.
package com.novelrealm.mobile.core.data.source.madara

import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.http.get
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.online.asJsoup
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.data.source.theme.ThemeSettings
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

/** A listing of the archive pages: its order, the path of its archive, and the words searched. */
private data class ArchiveQuery(val order: String, val path: String, val query: String = "")

/**
 * A site of Madara read from its archive pages, `/manga/page/2/?m_orderby=views`, for the sites whose
 * `admin-ajax.php` is closed or answers nothing: the order and one genre filter the novels, as the site's own pages do.
 * Open, as keiyoushi's MadaraNoAjax is, for the class of a site that changes some of its hooks.
 */
open class MadaraNoAjax(themeSettings: ThemeSettings, network: OkHttpClient, filterCache: FilterDataCache) :
    MadaraBase(themeSettings, network, filterCache) {

    override suspend fun getPopularNovel(page: Int): NovelsPage =
        archivePage(page, ArchiveQuery("views", archivePath()))

    override suspend fun getLatestUpdates(page: Int): NovelsPage =
        archivePage(page, ArchiveQuery("latest", archivePath()))

    override fun getFilterList(data: JsonElement?): FilterList =
        if (settings.catalogue.filters.enabled) madaraNoAjaxFilters(filterOptions, siteGenres(data)) else FilterList()

    override suspend fun getSearchNovelList(page: Int, query: String, filters: FilterList): NovelsPage {
        val genre = filters.filterIsInstance<SingleGenreFilter>().firstOrNull()?.genre()
        val order = filters.filterIsInstance<SortFilter>().firstOrNull()?.selectedValue().orEmpty()

        return when {
            genre != null -> archivePage(page, ArchiveQuery(order, genre.path, query))
            query.isBlank() -> archivePage(page, ArchiveQuery(order, archivePath()))
            else -> htmlSearch(page, query, order)
        }
    }

    private suspend fun archivePage(page: Int, archive: ArchiveQuery): NovelsPage {
        val catalogue = settings.catalogue
        val url = requireNotNull(baseUrl.toHttpUrl().resolve(archive.path)) { "No archive at ${archive.path}" }
            .newBuilder()
            .apply {
                if (page > 1) addPathSegments("page/$page/")

                if (archive.order.isNotBlank()) addQueryParameter(catalogue.orderParam, archive.order)

                if (archive.query.isNotBlank()) addQueryParameter(catalogue.searchParam, archive.query)
            }
            .build()
        val document = client.get(url, headers).asJsoup()

        return NovelsPage(pages.archive(document, ::novelFromElement), pages.hasNextPage(document))
    }

    // The search page of the theme shows the cards of the archive on some sites and its own on the others.
    private suspend fun htmlSearch(page: Int, query: String, order: String): NovelsPage {
        val catalogue = settings.catalogue
        val url = baseUrl.toHttpUrl().newBuilder()
            .apply { if (page > 1) addPathSegments("page/$page/") }
            .addQueryParameter(catalogue.searchParam, query)
            .addQueryParameter("post_type", "wp-manga")
            .apply { if (order.isNotBlank()) addQueryParameter(catalogue.orderParam, order) }
            .build()
        val document = client.get(url, headers).asJsoup()
        val novels = pages.archive(document, ::novelFromElement)
            .ifEmpty { pages.searchCards(document, ::novelFromElement) }

        return NovelsPage(novels, pages.hasNextPage(document))
    }
}
