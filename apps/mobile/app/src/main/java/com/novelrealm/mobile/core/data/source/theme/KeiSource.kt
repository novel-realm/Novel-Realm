// Copyright 2015 Javier Tomás
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from keiyoushi/extensions-source at f8ef75b4, core/src/main/kotlin/keiyoushi/source/KeiSource.kt.
// Modified for Novel Realm: built from a site file, its id derived from the key of the site; novels in place of manga
// and the text of a chapter in place of its pages; one model, so without the conversions to the extensions-lib types;
// the filter cache in FilterDataCache. Left out: the base URL fetched from the site, the related novels, the guard
// against two updates of one novel at once, the reflection that made the headers not lazy, and the browser headers
// and compression interceptors, which belong to the client of the sites.
package com.novelrealm.mobile.core.data.source.theme

import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.filter.Filter
import com.novelrealm.mobile.core.data.source.filter.FilterLabel
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.http.RateLimitInterceptor
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.sitenetwork.cloudflare.CloudflareInterceptor
import com.novelrealm.mobile.core.sitenetwork.images.SiteHosts
import com.novelrealm.mobile.core.sitenetwork.ratelimit.RateLimit
import com.novelrealm.mobile.core.sitenetwork.ratelimit.RateLimitInterceptor as HostRateLimitInterceptor
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient

/**
 * The base of the sources built from a site file of `extensions/`: those of a theme and those with a Kotlin class of
 * their own. Its id comes from the key of the site, never renamed, so that a site renamed keeps its pins and library.
 */
abstract class KeiSource(
    protected val site: SiteDefinition,
    network: OkHttpClient,
    private val filterCache: FilterDataCache,
) : HttpSource(network) {

    override val name: String get() = site.name

    override val lang: String get() = site.language

    override val baseUrl: String get() = site.baseUrl

    override val supportsLatest: Boolean get() = true

    override val key: String get() = site.key

    /**
     * The budgets the source declares for its hosts, which the registry of the sites gives each of [hosts], so that
     * browsing, reading, the downloads and the update of the library share one budget per host.
     */
    open val hostBudgets: List<RateLimit> get() = emptyList()

    /** The hosts of the site: that of its address, then those of its mirrors. */
    val hosts: List<String> get() = (listOf(site.baseUrl) + site.mirrors).mapNotNull { it.toHttpUrlOrNull()?.host }
        .distinct()

    /** The addresses the site answers on, at which a link pasted in the search opens, `www.` aside, or under them. */
    protected open val addresses: List<String> get() = listOf(site.baseUrl) + site.mirrors

    private val siteHosts by lazy { SiteHosts(mapOf(site.key to addresses)) }

    /**
     * The address an image of the site at [url] is read from: its own, unless the pages of the site still name a host
     * of images that no longer serves them, which a source then swaps for the host that does.
     */
    open fun imageUrl(url: HttpUrl): HttpUrl = url

    /** Adds the interceptors of the source, such as its rate limit, and its timeouts. */
    protected open fun OkHttpClient.Builder.configureClient(): OkHttpClient.Builder = this

    // The challenge of Cloudflare is solved after the interceptors of the source, then the budget of the host counts
    // each request that goes on, the one sent again after a challenge included. The rate limit of the source is the
    // last network interceptor, so that what it counts is what leaves.
    final override val client: OkHttpClient by lazy {
        network.newBuilder().configureClient().apply {
            interceptors().moveLast { it is CloudflareInterceptor }
            interceptors().moveLast { it is HostRateLimitInterceptor }
            networkInterceptors().moveLast { it is RateLimitInterceptor }
        }.build()
    }

    /** Adds the headers of the source; the `Referer` is set already. */
    protected open fun Headers.Builder.configureHeaders(): Headers.Builder = this

    final override fun headersBuilder(): Headers.Builder =
        super.headersBuilder().set("Referer", "$baseUrl/").configureHeaders()

    /** A page of the novels matching [query] and [filters]; a query that is an address goes to [getNovelsByUrl]. */
    abstract suspend fun getSearchNovelList(page: Int, query: String, filters: FilterList): NovelsPage

    /** The novel at [url], an address pasted in the search, put at the host of the site, or null when it names none. */
    protected abstract suspend fun getNovelByUrl(url: HttpUrl): SNovel?

    /** The novels at [url], a listing of the site pasted in the search; by default the one novel it names. */
    protected open suspend fun getNovelsByUrl(url: HttpUrl, page: Int): NovelsPage =
        NovelsPage(listOfNotNull(getNovelByUrl(url)), hasNextPage = false)

    // An address of another site opens nothing, without a request.
    final override suspend fun getSearchNovel(page: Int, query: String, filters: FilterList): NovelsPage {
        val url = query.toHttpUrlOrNull()

        return when {
            url == null -> getSearchNovelList(page, query, filters)
            siteHosts.siteAt(url.host) != null -> getNovelsByUrl(url.at(baseUrl.toHttpUrl()), page)
            else -> NovelsPage(emptyList(), hasNextPage = false)
        }
    }

    /** Whether the filters need data from the site, such as its genres: [fetchFilterData] then fetches it. */
    protected open val supportsFilterFetching: Boolean get() = false

    /** The data of the filters from the site, fetched separately so the listing can open without it. */
    protected open suspend fun fetchFilterData(): JsonElement = JsonNull

    /** The filters from [data], fetched earlier, or those without data when null: no I/O, it runs on the caller. */
    protected open fun getFilterList(data: JsonElement?): FilterList = FilterList()

    // Until the data is fetched, the filters without data come with a hint, and the fetch starts in the background.
    final override suspend fun getFilterList(): FilterList {
        if (!supportsFilterFetching) return getFilterList(data = null)

        val kept = filterCache.read()
        val built = kept?.data?.toFilters { getFilterList(it) }

        // An answer that gives no filter, such as a notice in place of the page, must not be kept for three days
        if (built == null || !kept.fresh) {
            filterCache.refresh(force = kept != null && built == null) {
                fetchFilterData().also { data ->
                    requireNotNull(data.toFilters { getFilterList(it) }) { "$name answered no data for its filters" }
                }
            }
        }

        return built ?: FilterList(
            buildList {
                addAll(getFilterList(data = null))

                if (isNotEmpty()) add(Filter.Separator())

                add(Filter.Header(FilterLabel.FETCH_HINT.key))
            },
        )
    }
}

/** The filters [build] makes of this data, or null when it adds none to those without data: another shape, or empty. */
private fun JsonElement.toFilters(build: (JsonElement?) -> FilterList): FilterList? = try {
    build(this).takeIf { it.size > build(null).size }
} catch (_: IllegalArgumentException) {
    null
}

/** This address at the scheme, the host and the port of [home]. */
private fun HttpUrl.at(home: HttpUrl): HttpUrl =
    newBuilder().scheme(home.scheme).host(home.host).port(home.port).build()

private fun MutableList<Interceptor>.moveLast(predicate: (Interceptor) -> Boolean) {
    firstOrNull(predicate)?.let { interceptor ->
        remove(interceptor)
        add(interceptor)
    }
}
