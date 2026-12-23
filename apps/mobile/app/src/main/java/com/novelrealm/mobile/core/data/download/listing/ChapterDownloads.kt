// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, the download state of the lists of app/src/main/java/eu/kanade/tachiyomi/ui/
// manga/MangaViewModel.kt and app/src/main/java/eu/kanade/tachiyomi/ui/updates/UpdatesViewModel.kt (the combine of
// downloadCache.changes and queueState, toChapterListItems, toUpdateItems, runChapterDownloadActions,
// downloadChapters, deleteChapters and cancelDownload).
// Modified for Novel Realm: one class the novel page, Updates and the library share; a change of a queued chapter's
// state reads the list again instead of overriding its row, a chapter being one text with no page progress; a row of
// Updates is found by its source and address, its novel's address being unknown to it.
package com.novelrealm.mobile.core.data.download.listing

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.download.manager.DownloadManager
import com.novelrealm.mobile.core.data.download.manager.getDownloadCounts
import com.novelrealm.mobile.core.data.download.manager.getDownloadedChapterIds
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.download.queue.statusFlow
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.database.driver.pausedWhileUnsubscribed
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/** A chapter a row knows by its id, its novel's source and its own address, as a row of Updates does. */
data class DownloadKey(val chapterId: Long, val sourceId: Long, val chapterUrl: String)

/**
 * Where the chapters of a list stand in the downloads, as Mihon's screens join them to their rows: queued, downloading
 * or failed as the queue says, else downloaded as the cache says. [downloadedOnly] is Mihon's mode that shows only
 * what is downloaded. The rest are the downloads a row's indicator, a selection or a menu asks for.
 */
class ChapterDownloads(private val manager: DownloadManager, val downloadedOnly: Flow<Boolean> = flowOf(false)) {

    /**
     * Emits at once, then each time the files, the queue or the state of a queued chapter change, for a list to ask
     * [statesOf] again; held back while its screen is hidden, as Mihon's downloadCache.changes and queueState are.
     */
    val changes: Flow<Unit>
        get() = merge(manager.cacheChanges, manager.queueState.map { }, manager.queueState.statusFlow().map { })
            .pausedWhileUnsubscribed()

    /** Mihon's toChapterListItems: the state of each of [chapters] of [novel] that is queued or downloaded. */
    fun statesOf(novel: Novel, chapters: List<Chapter>): Map<Long, Download.State> {
        val downloaded = manager.getDownloadedChapterIds(chapters, novel)

        return statesOf(chapters, Chapter::id) { it.id in downloaded }
    }

    /** Mihon's toUpdateItems: the same for rows that know their chapter's source and address only. */
    fun statesOf(keys: List<DownloadKey>): Map<Long, Download.State> =
        statesOf(keys, DownloadKey::chapterId) { manager.targets.cache.isChapterDownloaded(it.sourceId, it.chapterUrl) }

    /** How many chapters of each of [novels] are downloaded, by novel id, as the library counts them. */
    fun counts(novels: List<Novel>): Map<Long, Int> = manager.getDownloadCounts(novels)

    /** Queues the [chapters] of [novel] not downloaded yet; [retry] starts the queue again, as after a failure. */
    suspend fun download(novel: Novel, chapters: List<Chapter>, retry: Boolean = false) {
        manager.downloadChapters(novel, chapters)

        if (retry) manager.startDownloads()
    }

    /** Mihon's "download now": [chapterId] before the rest of the queue. */
    suspend fun startNow(chapterId: Long) = manager.startDownloadNow(chapterId)

    suspend fun cancel(chapterId: Long) {
        val queued = manager.queueState.value.find { it.chapter.id == chapterId } ?: return

        manager.cancelQueuedDownloads(listOf(queued))
    }

    /** Deletes the downloads of [chapters] of [novel], but those the settings keep. */
    suspend fun delete(novel: Novel, chapters: List<Chapter>) = manager.deleteChapters(chapters, novel)

    /** Whether a chapter of [novel] is in the queue, which [deleteNovel] empties of it. */
    fun isQueued(novel: Novel): Boolean = manager.queueState.value.any { it.novel.id == novel.id }

    /** Every download of [novel], as Mihon deletes them for a novel leaving the library when the member asks. */
    suspend fun deleteNovel(novel: Novel) = manager.deleteNovel(novel)

    /** Runs [action] on the chapters of [chapterIds], known by id only, grouped by their novel. */
    suspend fun byNovel(chapterIds: List<Long>, action: suspend (Novel, List<Chapter>) -> Unit) {
        val lookups = manager.lookups
        val chapters = chapterIds.mapNotNull { lookups.chapters.getChapterById(it) }

        chapters.groupBy { it.novelId }.forEach { (novelId, ofNovel) ->
            lookups.novels.getNovelOrNull(novelId)?.let { action(it, ofNovel) }
        }
    }

    private inline fun <T> statesOf(items: List<T>, id: (T) -> Long, downloaded: (T) -> Boolean):
        Map<Long, Download.State> {
        val queued = manager.queueState.value.associateBy { it.chapter.id }
        val states = HashMap<Long, Download.State>()

        items.forEach { item ->
            val chapterId = id(item)
            val state = queued[chapterId]?.status ?: Download.State.DOWNLOADED.takeIf { downloaded(item) }

            if (state != null && state != Download.State.NOT_DOWNLOADED) states[chapterId] = state
        }

        return states
    }
}

fun ChapterDownloads.hasDownloads(novel: Novel): Boolean = (counts(listOf(novel))[novel.id] ?: 0) > 0

/** [ChapterDownloads.download] for chapters known by id only. */
suspend fun ChapterDownloads.download(chapterIds: List<Long>, retry: Boolean = false) =
    byNovel(chapterIds) { novel, chapters -> download(novel, chapters, retry) }

/** [ChapterDownloads.delete] for chapters known by id only. */
suspend fun ChapterDownloads.delete(chapterIds: List<Long>) =
    byNovel(chapterIds) { novel, chapters -> delete(novel, chapters) }
