// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/reader/loader/ChapterLoader.kt
// (the order its page loaders are chosen in) and the text half of HttpPageLoader.kt.
// Modified for Novel Realm: one text per chapter in place of a list of pages; the texts of the last chapters read kept
// in memory, as Mihon keeps the pages of the chapters around the one read; a downloaded text first, then the cache of
// the texts read online, then the site, whose answer the cache keeps; a source looked up by the family of the site,
// which its language variants share.
package com.novelrealm.mobile.core.data.chaptercache

import com.novelrealm.mobile.core.data.source.catalogue.Source
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.online.HttpSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** The texts kept in memory: the chapter read, the one before it and the one after it, as Mihon keeps their pages. */
private const val MEMORY_TEXTS = 3

private const val LOAD_FACTOR = 0.75f

/** A chapter to read: where it is on its family's site, the address of its novel, and the chapter its source reads. */
data class TextRequest(val chapter: CachedChapter, val novelUrl: String, val sourceId: Long, val remote: SChapter)

/** The novel's source is not in the index of the extensions: its texts can only come from the phone. */
class MissingSourceException(familyKey: String) : Exception("No source for the site family $familyKey")

/**
 * Loads the text of a chapter, never waiting on anything but where the text is: the memory, the download, the cache,
 * then the site. [sources] gives the source of a request, null when the index lists none for its family.
 */
class ChapterTextLoader(
    private val downloads: DownloadedTexts,
    private val cache: ChapterCache,
    private val sources: suspend (TextRequest) -> Source?,
    private val io: CoroutineDispatcher,
) {

    private val memory = object : LinkedHashMap<CachedChapter, String>(MEMORY_TEXTS, LOAD_FACTOR, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CachedChapter, String>?): Boolean =
            size > MEMORY_TEXTS
    }

    /** The text of [request] if it is in memory, without suspending: the reader then draws it in its first frame. */
    fun peek(request: TextRequest): String? = synchronized(memory) { memory[request.chapter] }

    suspend fun isDownloaded(request: TextRequest): Boolean =
        withContext(io) { downloads.isDownloaded(request.chapter, request.novelUrl) }

    /** The page of [request] on its site, which the WebView opens when the site gave no text. */
    suspend fun pageUrl(request: TextRequest): String? =
        (sources(request) as? HttpSource)?.getChapterUrl(request.remote)

    /** The text of [request], from the first place that has it; a site's failure is thrown as the source threw it. */
    suspend fun load(request: TextRequest): String {
        peek(request)?.let { return it }

        val text = withContext(io) { fromPhone(request) } ?: fromSite(request)

        synchronized(memory) { memory[request.chapter] = text }

        return text
    }

    private suspend fun fromPhone(request: TextRequest): String? =
        downloads.read(request.chapter, request.novelUrl) ?: cache.getText(request.chapter)

    private suspend fun fromSite(request: TextRequest): String {
        val source = sources(request) ?: throw MissingSourceException(request.chapter.familyKey)
        val text = withContext(io) { source.getChapterText(request.remote) }

        cache.keepText(request.chapter, text)

        return text
    }
}
