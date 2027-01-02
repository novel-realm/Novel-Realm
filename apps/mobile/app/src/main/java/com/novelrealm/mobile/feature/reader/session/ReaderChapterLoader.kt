// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/reader/ReaderViewModel.kt (init,
// getChapterList, loadChapter, preload) and app/src/main/java/eu/kanade/tachiyomi/ui/reader/loader/ChapterLoader.kt.
// Modified for Novel Realm: the part of Mihon's reader view model that loads, apart from its state; the chapter and its
// novel read first, so that the text is asked for before the list of the novel; one text per chapter, from
// ChapterTextLoader; the preparation of a text (its words shaped) in place of the pages decoded.
package com.novelrealm.mobile.feature.reader.session

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chaptercache.TextRequest
import com.novelrealm.mobile.core.data.chaptertext.ReaderRepository
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.sitenetwork.checks.Unattended
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A chapter of the phone's database and its novel, as the reader opens them. */
data class ReaderChapter(val novel: Novel, val chapter: Chapter, val language: String, val pageUrl: String? = null)

/**
 * Loads what the reader shows: the chapter and its novel, the novel's chapters read once as Mihon's reader does,
 * which give the neighbours, and the texts, preparing each for its first frame. [scope] runs the preloads.
 */
class ReaderChapterLoader(private val repository: ReaderRepository, private val scope: CoroutineScope) {

    /** The chapters of the novel, from the first, read once and kept as the reader marks them. */
    var chapters: List<Chapter> = emptyList()
        private set

    private var preloaded: Long? = null
    private var completed: Long? = null

    /**
     * The chapter [chapterId] and its novel, null when the database no longer holds them. The row is read each time,
     * so that a chapter opened again carries the position and the state written since the list was read.
     */
    suspend fun chapter(chapterId: Long): ReaderChapter? {
        val chapter = repository.getChapter(chapterId) ?: return null

        return repository.getNovel(chapter.novelId)?.let { novel ->
            ReaderChapter(novel, chapter, repository.site(novel.listedBy)?.language.orEmpty())
        }
    }

    /**
     * The chapter of [opened] among those of its novel, read when the list does not hold it yet, as on the first
     * opening or after the site listed new chapters.
     */
    suspend fun viewerChapters(opened: ReaderChapter): ViewerChapters {
        val chapterId = opened.chapter.id

        if (chapters.none { it.id == chapterId }) chapters = repository.getChapters(opened.novel, opened.chapter)

        return viewerChapters(chapters, chapterId, listPending = needsCompletion(opened.novel))
            ?: ViewerChapters(opened.chapter, null, null, 0, 0)
    }

    private fun needsCompletion(novel: Novel) = novel.chapterListCompleteAt == null && completed != novel.id

    /**
     * The chapter of [opened] in the whole list of its novel, when the phone held only some of it, as a chapter opened
     * from a message or a notification does: null when the list was whole, was asked for already, or drops the chapter.
     */
    suspend fun completedChapters(opened: ReaderChapter): ViewerChapters? {
        val novel = opened.novel

        if (!needsCompletion(novel)) return null

        withContext(Unattended) { repository.completeList(novel, opened.chapter.id) }

        completed = novel.id
        chapters = repository.getChapters(novel, opened.chapter)

        return viewerChapters(chapters, opened.chapter.id)
    }

    /** Keeps [chapterId] marked read in the list, as the finish wrote it, for the next deletion and duplicates. */
    fun markRead(chapterId: Long) {
        chapters = chapters.map { if (it.id == chapterId) it.copy(read = true) else it }
    }

    suspend fun request(opened: ReaderChapter): TextRequest = repository.textRequest(opened.novel, opened.chapter)

    fun peek(request: TextRequest): String? = repository.peekText(request)

    suspend fun load(request: TextRequest): ApiResult<String> = repository.loadText(request)

    /** Shapes the words of [content], the text of [chapterId], from the paragraph [block] the page opens on. */
    fun shape(chapterId: Long, content: String, block: Int) {
        repository.preparation.shapeText(chapterId, content, block)
    }

    /**
     * Mihon's preload of the next chapter: its text brought into memory and its words shaped from its top, so that
     * opening it shows its text in the first frame. Once per chapter, and never with a check of the site over the one
     * being read.
     */
    fun preload(novel: Novel, chapter: Chapter) {
        if (preloaded == chapter.id) return

        preloaded = chapter.id
        scope.launch(Unattended) {
            val loaded = repository.loadText(repository.textRequest(novel, chapter))

            if (loaded is ApiResult.Success) shape(chapter.id, loaded.data, 0)
        }
    }
}
