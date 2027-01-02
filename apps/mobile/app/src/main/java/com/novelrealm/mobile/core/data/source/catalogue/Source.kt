// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, source-api/src/main/kotlin/eu/kanade/tachiyomi/source/Source.kt.
// Modified for Novel Realm: novels in place of manga, the text of a chapter in place of its pages, without the
// deprecated RxJava calls, a chapter list that lists none refused as Mihon's SyncChaptersWithSource refuses it, and
// a chapter list a site serves in several answers given page by page.
package com.novelrealm.mobile.core.data.source.catalogue

import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.novel.SNovelUpdate
import com.novelrealm.mobile.core.data.source.novel.synced
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * A place novels are read from. Its calls go to the network and are not main-safe: a caller runs them on an IO
 * dispatcher, as Mihon's browse and library update do.
 */
interface Source {

    /** Unique among the sources, and stable: the pins, the hidden sources and the last one used keep it. */
    val id: Long

    val name: String

    val lang: String
        get() = ""

    val supportsLatest: Boolean

    suspend fun getFilterList(): FilterList = FilterList()

    suspend fun getPopularNovel(page: Int): NovelsPage

    suspend fun getLatestUpdates(page: Int): NovelsPage

    suspend fun getSearchNovel(page: Int, query: String, filters: FilterList): NovelsPage

    /**
     * The details of [novel], its chapters, or both, as asked. What is not asked for may come back as given: the
     * caller applies only what it asked for.
     */
    suspend fun getNovelUpdate(
        novel: SNovel,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SNovelUpdate

    /** The text of [chapter], its paragraphs separated by line breaks. */
    suspend fun getChapterText(chapter: SChapter): String

    /**
     * The chapters of [novel] in the pages the site serves them, each as it arrives, in the order of the site; a
     * chapter may come again in a later page when the list moved meanwhile. By default the whole list, as one page.
     */
    fun getChapterPages(novel: SNovel): Flow<List<SChapter>> =
        flow { emit(getNovelUpdate(novel, emptyList(), fetchDetails = false, fetchChapters = true).chapters()) }
}

suspend fun Source.getNovelDetails(novel: SNovel): SNovel =
    getNovelUpdate(novel, emptyList(), fetchDetails = true, fetchChapters = false).novel()

/**
 * The chapters of [novel], their names and numbers as Mihon's sync keeps them; a site that lists none fails with
 * [NoChaptersException], as Mihon's sync refuses it.
 */
suspend fun Source.getChapterList(novel: SNovel): List<SChapter> =
    getNovelUpdate(novel, emptyList(), fetchDetails = false, fetchChapters = true).chapters().synced(novel.title)
        .ifEmpty { throw NoChaptersException(novel.url) }

/**
 * The chapters of [novel] as the site gives them, after each of its pages: every chapter so far, as [getChapterList]
 * gives them, each once, where it came first; the last list is the whole one. A site that lists none fails with
 * [NoChaptersException], and one that fails after a page fails once the chapters before have been given.
 */
fun Source.getChapterListUpdates(novel: SNovel): Flow<List<SChapter>> = flow {
    val gathered = LinkedHashMap<String, SChapter>()

    getChapterPages(novel).collect { page ->
        val before = gathered.size

        page.synced(novel.title).forEach { gathered.putIfAbsent(it.url, it) }

        if (gathered.size > before) emit(gathered.values.toList())
    }

    if (gathered.isEmpty()) throw NoChaptersException(novel.url)
}
