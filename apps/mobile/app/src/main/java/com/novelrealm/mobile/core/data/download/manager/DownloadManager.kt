// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/data/download/DownloadManager.kt.
// Modified for Novel Realm: manga renamed novel; the lookups and the reading of a downloaded text are extensions in
// DownloadManagerQueries.kt, to fit the repository's limits; no page list, a chapter being one text; no folder to
// rename, the folders being named by address; a deletion asked by the member spares nothing, where Mihon's keeps the
// bookmarks and the excluded categories, which DeleteDownload keeps here from the deletions nobody asked; a deletion
// takes the novel's keys, so that the pending deletions, shared by every profile, need no row of one profile.
package com.novelrealm.mobile.core.data.download.manager

import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.download.files.DownloadProvider
import com.novelrealm.mobile.core.data.download.files.DownloadTargets
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.download.queue.Downloader
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.source.catalogue.Source
import com.novelrealm.mobile.core.preference.settings.DownloadPreferences
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** The source [Novel] reads its chapters from, when the profile has it. */
fun interface DownloadSourceLookup {
    suspend fun sourceOf(novel: Novel): Source?
}

/** Starts the work that runs the downloader, and tells whether it runs: WorkManager on the device. */
interface DownloadWorkControl {
    val isRunning: Flow<Boolean>

    fun start()
}

/** What the manager reads of the open profile: its novels, chapters and categories, its sources and its settings. */
class DownloadLookups(
    val novels: NovelRepository,
    val chapters: ChapterRepository,
    val categories: NovelCategoryRepository,
    val allCategories: suspend () -> List<Category>,
    val sources: DownloadSourceLookup,
    val preferences: DownloadPreferences,
)

/** The one entry to the downloads: the queue, the chapters downloaded, and their deletion. */
class DownloadManager(
    internal val downloader: Downloader,
    internal val targets: DownloadTargets,
    internal val pendingDeleter: DownloadPendingDeleter,
    internal val lookups: DownloadLookups,
    private val work: DownloadWorkControl,
    internal val io: CoroutineContext,
) {

    val queueState: StateFlow<List<Download>> get() = downloader.queueState

    val isDownloaderRunning: Flow<Boolean> get() = work.isRunning

    /** Tells each time the downloaded chapters change, for the lists that show them to ask the cache again. */
    val cacheChanges: Flow<Unit> get() = targets.cache.changes

    fun startDownloads() {
        if (downloader.isRunning) return

        work.start()
    }

    suspend fun pauseDownloads() {
        downloader.stop(pause = true)
    }

    suspend fun clearQueue() {
        downloader.updateQueue { emptyList() }
        downloader.stop()
    }

    /** Downloads [chapterId] before the rest of the queue, queuing it when it is not queued. */
    suspend fun startDownloadNow(chapterId: Long) {
        val toAdd = queueState.value.find { it.chapter.id == chapterId } ?: downloadFromChapterId(chapterId) ?: return

        downloader.updateQueue { queue ->
            val (existing, others) = queue.partition { it.chapter.id == chapterId }

            listOf(existing.firstOrNull() ?: toAdd) + others
        }

        startDownloads()
    }

    /** Orders the queue as [downloads], the downloads they leave out coming after them. */
    suspend fun reorderQueue(downloads: List<Download>) {
        downloader.updateQueue { queue ->
            val queueById = queue.associateBy { it.chapter.id }
            val orderedIds = downloads.mapTo(HashSet()) { it.chapter.id }

            downloads.mapNotNull { queueById[it.chapter.id] } + queue.filter { it.chapter.id !in orderedIds }
        }
    }

    /** Queues the [chapters] of [novel] not downloaded yet, and starts the downloader when [autoStart] says so. */
    suspend fun downloadChapters(novel: Novel, chapters: List<Chapter>, autoStart: Boolean = true) {
        val source = lookups.sources.sourceOf(novel) ?: return
        val downloaded = targets.cache.getDownloadedChapterIds(chapters, novel)
        val downloads = chapters.filter { it.id !in downloaded }.map { Download(source, novel, it) }

        if (downloader.queueChapters(downloads) && autoStart) startDownloads()
    }

    suspend fun cancelQueuedDownloads(downloads: List<Download>) {
        downloader.dequeue(downloads.mapTo(HashSet()) { it.chapter.id })
    }

    /** Deletes the downloads of [chapters] of [novel], which the member chose: the settings keep none of them. */
    suspend fun deleteChapters(chapters: List<Chapter>, novel: Novel) {
        if (chapters.isEmpty()) return

        downloader.dequeue(chapters.mapTo(HashSet()) { it.id })
        deleteFiles(novel.source, novel.url, chapters.map(Chapter::url))
    }

    /** Deletes every download of [novel], and its queued chapters when [removeQueued]. */
    suspend fun deleteNovel(novel: Novel, removeQueued: Boolean = true) {
        val queued = queueState.value.filter { it.novel.id == novel.id }.mapTo(HashSet()) { it.chapter.id }

        if (removeQueued && queued.isNotEmpty()) downloader.dequeue(queued)

        withContext(io) {
            targets.provider.findNovelDir(novel)?.let { dir ->
                dir.deleteRecursively()
                dir.parentFile?.deleteIfEmpty()
            }
        }

        targets.cache.removeNovel(novel.source, novel.url)
    }

    /** Deletes the files of the chapters at [chapterUrls], then the novel's folder when it is left empty. */
    internal suspend fun deleteFiles(sourceId: Long, novelUrl: String, chapterUrls: List<String>) {
        withContext(io) {
            val dir = targets.provider.findNovelDir(sourceId, novelUrl) ?: return@withContext

            chapterUrls.forEach { File(dir, DownloadProvider.getChapterFileName(it)).delete() }

            if (dir.deleteIfEmpty()) dir.parentFile?.deleteIfEmpty()
        }

        targets.cache.removeChapters(sourceId, novelUrl, chapterUrls)
    }
}

private fun File.deleteIfEmpty(): Boolean = listFiles()?.isEmpty() == true && delete()
