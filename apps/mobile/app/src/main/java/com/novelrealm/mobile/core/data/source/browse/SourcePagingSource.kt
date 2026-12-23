// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, data/src/main/java/tachiyomi/data/source/SourcePagingSource.kt.
// Modified for Novel Realm: one paging source for the three listings, on the dispatcher it is given; a page that failed
// or held nothing leaves no answer in the cache of the site.
package com.novelrealm.mobile.core.data.source.browse

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novellookup.NetworkToLocalNovel
import com.novelrealm.mobile.core.data.novellookup.toDomainNovel
import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.catalogue.sourceResult
import com.novelrealm.mobile.core.data.source.http.uncachedUnlessKept
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.online.HttpSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.Cache

private const val FIRST_PAGE = 1

/**
 * The pages of a [listing] of [source], from 1, each stored by [networkToLocalNovel] in one transaction: the screen
 * shows the rows of the phone, and a novel listed again finds its row. A page the site lists again, as a popular list
 * does while it moves, keeps only the novels not shown yet; an empty first page is a [NoResultsException]. A page that
 * failed or held nothing leaves no answer in the cache of the site, so that Retry asks the site again.
 */
class SourcePagingSource(
    private val source: CatalogueSource,
    private val listing: SourceListing,
    private val networkToLocalNovel: NetworkToLocalNovel,
    private val ioDispatcher: CoroutineDispatcher,
) : PagingSource<Int, Novel>() {

    private val seenNovels = hashSetOf<String>()

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Novel> {
        val page = params.key ?: FIRST_PAGE
        val result = sourceResult {
            val novelsPage = withContext(ioDispatcher) {
                uncachedUnlessKept(source.siteCache(), { it.novels.isNotEmpty() }) { requestPage(page) }
            }.takeIf { it.novels.isNotEmpty() } ?: throw NoResultsException()

            val novels = novelsPage.novels.map { it.toDomainNovel(source.id) }
                .filter { seenNovels.add(it.url) }
                .let { networkToLocalNovel(it, (listing as? SourceListing.Search)?.query.orEmpty()) }

            LoadResult.Page(novels, prevKey = null, nextKey = if (novelsPage.hasNextPage) page + 1 else null)
        }

        return result.getOrElse { LoadResult.Error(it) }
    }

    override fun getRefreshKey(state: PagingState<Int, Novel>): Int? = state.anchorPosition?.let { position ->
        val anchorPage = state.closestPageToPosition(position)

        anchorPage?.prevKey ?: anchorPage?.nextKey
    }

    private suspend fun requestPage(page: Int): NovelsPage = when (listing) {
        SourceListing.Popular -> source.getPopularNovel(page)
        SourceListing.Latest -> source.getLatestUpdates(page)
        is SourceListing.Search -> source.getSearchNovel(page, listing.query, listing.filters)
    }
}

/** The cache of the client [this] source reads its site with, which every client of the sites shares. */
fun CatalogueSource.siteCache(): Cache? = (this as? HttpSource)?.client?.cache

/** A listing whose first page holds nothing. */
class NoResultsException : Exception("The source found no novel")
