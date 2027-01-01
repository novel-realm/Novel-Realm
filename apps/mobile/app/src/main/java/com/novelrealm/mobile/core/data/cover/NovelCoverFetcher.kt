// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/data/coil/MangaCoverFetcher.kt.
// Modified for Novel Realm: manga renamed novel; one factory takes a Novel or a NovelCover; no local source, so no
// content URI; the call goes through the calls of the images of the app, which reach a site through its source's
// client, whatever the host of the cover; the image loader's own interceptor already shares a request made twice at
// once, so the fetcher does not again; the writes to the cover cache are in CoverFiles; an answer copied into the
// cover cache is closed; the steps of a fetch are split into functions of fewer returns.
package com.novelrealm.mobile.core.data.cover

import coil3.Extras
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.disk.DiskCache
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.getOrDefault
import coil3.request.Options
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelCover
import com.novelrealm.mobile.core.data.novel.asNovelCover
import com.novelrealm.mobile.core.data.source.http.await
import com.novelrealm.mobile.core.sitenetwork.images.SourceClient
import com.novelrealm.mobile.core.sitenetwork.images.imageOf
import java.io.File
import java.io.IOException
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.Request
import okhttp3.Response
import okio.FileSystem
import okio.Path.Companion.toOkioPath

private const val HTTP_NOT_MODIFIED = 304

private val CACHE_CONTROL_NO_STORE = CacheControl.Builder().noStore().build()
private val CACHE_CONTROL_NO_NETWORK_NO_CACHE = CacheControl.Builder().noCache().onlyIfCached().build()

/** What every cover fetch shares: the calls of the images, the cover cache, and what a source reads its site with. */
class CoverFetching(
    val calls: Lazy<Call.Factory>,
    val coverCache: CoverCache,
    val source: suspend (sourceId: Long) -> SourceClient?,
)

/**
 * The cover of a novel: its custom cover when it is in the library and has one, else the image at its address. A
 * library novel's cover is kept in [CoverCache], any other in the image loader's disk cache.
 */
class NovelCoverFetcher(
    private val cover: NovelCover,
    private val options: Options,
    private val fetching: CoverFetching,
    private val imageLoader: ImageLoader,
) : Fetcher {

    private val diskCacheKey: String by lazy { checkNotNull(imageLoader.components.key(cover, options)) }

    private val files = CoverFiles(imageLoader, options, lazy { diskCacheKey })

    override suspend fun fetch(): FetchResult {
        // Use the custom cover if there is one, which only a library novel can have.
        if (options.extras.getOrDefault(USE_CUSTOM_COVER_KEY) && cover.isNovelFavorite) {
            val customCoverFile = fetching.coverCache.getCustomCoverFile(cover.customCover)

            if (customCoverFile?.exists() == true) return fileLoader(customCoverFile)
        }

        val url = cover.url ?: error("No cover specified")

        return when {
            url.startsWith("http", ignoreCase = true) -> httpLoader(url)
            url.startsWith("/") || url.startsWith("file://") -> fileLoader(File(url.substringAfter("file://")))
            else -> error("Invalid image")
        }
    }

    private fun fileLoader(file: File): FetchResult = SourceFetchResult(
        source = ImageSource(file = file.toOkioPath(), fileSystem = FileSystem.SYSTEM, diskCacheKey = diskCacheKey),
        mimeType = "image/*",
        dataSource = DataSource.DISK,
    )

    private suspend fun httpLoader(url: String): FetchResult {
        // Only a library novel's cover is cached apart.
        val libraryCoverCacheFile = if (cover.isNovelFavorite) {
            fetching.coverCache.getCoverFile(url) ?: error("No cover specified")
        } else {
            null
        }

        return if (libraryCoverCacheFile?.exists() == true && options.diskCachePolicy.readEnabled) {
            fileLoader(libraryCoverCacheFile)
        } else {
            cachedOrNetwork(url, libraryCoverCacheFile)
        }
    }

    private suspend fun cachedOrNetwork(url: String, libraryCoverCacheFile: File?): FetchResult {
        val snapshot = files.readFromDiskCache()

        try {
            if (snapshot != null) return fromSnapshot(snapshot, libraryCoverCacheFile)
        } catch (e: IOException) {
            snapshot?.close()

            throw e
        }

        return fromNetwork(executeNetworkRequest(url), libraryCoverCacheFile)
    }

    private fun fromSnapshot(snapshot: DiskCache.Snapshot, libraryCoverCacheFile: File?): FetchResult {
        // A novel added to the library since its cover was cached takes it into the cover cache.
        val snapshotCoverCache = files.moveSnapshotToCoverCache(snapshot, libraryCoverCacheFile)

        if (snapshotCoverCache != null) return fileLoader(snapshotCoverCache)

        return SourceFetchResult(source = files.imageSource(snapshot), mimeType = "image/*",
            dataSource = DataSource.DISK)
    }

    private fun fromNetwork(response: Response, libraryCoverCacheFile: File?): FetchResult {
        val responseBody = response.body

        try {
            val responseCoverCache = files.writeResponseToCoverCache(response, libraryCoverCacheFile)

            if (responseCoverCache != null) {
                // The image was copied from a peek of the answer, which leaves the answer itself open.
                response.close()

                return fileLoader(responseCoverCache)
            }

            return fromAnswer(response)
        } catch (e: IOException) {
            responseBody.close()

            throw e
        }
    }

    /** The answer kept in the image loader's disk cache, or the answer itself when no cache may keep it. */
    private fun fromAnswer(response: Response): FetchResult {
        val snapshot = files.writeToDiskCache(response)

        return if (snapshot != null) {
            SourceFetchResult(source = files.imageSource(snapshot), mimeType = "image/*",
                dataSource = DataSource.NETWORK)
        } else {
            SourceFetchResult(
                source = ImageSource(source = response.body.source(), fileSystem = FileSystem.SYSTEM),
                mimeType = "image/*",
                dataSource = if (response.cacheResponse != null) DataSource.DISK else DataSource.NETWORK,
            )
        }
    }

    private suspend fun executeNetworkRequest(url: String): Response {
        val response = fetching.calls.value.newCall(newRequest(url)).await()

        if (!response.isSuccessful && response.code != HTTP_NOT_MODIFIED) {
            response.close()

            throw IOException(response.message)
        }

        return response
    }

    private suspend fun newRequest(url: String): Request {
        val request = Request.Builder().url(url).imageOf(fetching.source(cover.sourceId))

        // A request without the network fails with 504 Unsatisfiable Request; the site's cache keeps no cover.
        val cacheControl = if (options.networkCachePolicy.readEnabled) CACHE_CONTROL_NO_STORE
            else CACHE_CONTROL_NO_NETWORK_NO_CACHE

        return request.cacheControl(cacheControl).build()
    }

    /** Mihon's MangaFactory and MangaCoverFactory: a novel, or the cover of one, as a list shows it. */
    class Factory<T : Any>(private val fetching: CoverFetching, private val cover: (T) -> NovelCover) :
        Fetcher.Factory<T> {

        override fun create(data: T, options: Options, imageLoader: ImageLoader): Fetcher =
            NovelCoverFetcher(cover(data), options, fetching, imageLoader)
    }

    companion object {
        /** Whether a library novel's custom cover is drawn in place of the site's, true unless a request says not. */
        val USE_CUSTOM_COVER_KEY = Extras.Key(true)

        fun novelFactory(fetching: CoverFetching) = Factory<Novel>(fetching) { it.asNovelCover() }

        fun novelCoverFactory(fetching: CoverFetching) = Factory<NovelCover>(fetching) { it }
    }
}
