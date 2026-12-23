// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, the lookups, downloadFromChapterId, enqueueChaptersToDelete,
// deletePendingChapters and getChaptersToDelete of app/src/main/java/eu/kanade/tachiyomi/data/download/
// DownloadManager.kt, and downloadChapters of app/src/main/java/eu/kanade/tachiyomi/data/notification/
// NotificationReceiver.kt.
// Modified for Novel Realm: extensions of DownloadManager, to fit the repository's limits; a downloaded chapter is read
// as its text; the categories a member excludes are named by uuid, the default one by "0" as in Mihon; a chapter
// marked read is excluded by its new mark; the settings are applied again as the pending chapters are deleted.
package com.novelrealm.mobile.core.data.download.manager

import com.novelrealm.mobile.core.data.category.filterOf
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.download.queue.Downloader
import com.novelrealm.mobile.core.data.novel.Novel
import java.io.IOException
import kotlinx.coroutines.withContext

/** The ids of the downloaded chapters among [chapters] of [novel]; the cache answers, never the disk. */
fun DownloadManager.getDownloadedChapterIds(chapters: List<Chapter>, novel: Novel): Set<Long> =
    targets.cache.getDownloadedChapterIds(chapters, novel)

fun DownloadManager.isChapterDownloaded(chapterUrl: String, novel: Novel): Boolean =
    targets.cache.isChapterDownloaded(chapterUrl, novel)

/** The chapters downloaded for every novel of every profile. */
fun DownloadManager.getDownloadCount(): Int = targets.cache.getTotalDownloadCount()

fun DownloadManager.getDownloadCounts(novels: List<Novel>): Map<Long, Int> = targets.cache.getDownloadCounts(novels)

/** The text of [chapter] as its site returned it, when it is downloaded; null when it is not, or no longer is. */
suspend fun DownloadManager.readChapterText(novel: Novel, chapter: Chapter): String? {
    val file = targets.provider.findChapterFile(novel, chapter) ?: return null

    return withContext(io) {
        try {
            file.readText()
        } catch (_: IOException) {
            null
        }
    }
}

/** Keeps the downloads of [chapters] of [novel] to delete when the reader closes, as the settings allow. */
suspend fun DownloadManager.enqueueChaptersToDelete(chapters: List<Chapter>, novel: Novel) {
    pendingDeleter.addChapters(getChaptersToDelete(chapters, novel), novel)
}

/** Deletes the downloads kept to delete, as the reader closes, but those the settings keep since. */
suspend fun DownloadManager.deletePendingChapters() {
    pendingDeleter.getPendingChapters().forEach {
        deleteFiles(it.sourceId, it.novelUrl, it.chapterUrls - getKeptSince(it))
    }
}

/**
 * The chapters of [pending] the settings keep now, as after a bookmark set past the end of the text. None when the
 * open profile does not have their novel: the settings let them go when they were added.
 */
private suspend fun DownloadManager.getKeptSince(pending: PendingDeletion): Set<String> {
    val novel = lookups.novels.getNovelByUrlAndSourceId(pending.novelUrl, pending.sourceId) ?: return emptySet()
    val chapters = lookups.chapters.getChaptersByNovelId(novel.id).filter { it.url in pending.chapterUrls }

    return (chapters - getChaptersToDelete(chapters, novel).toSet()).map { it.url }.toSet()
}

/**
 * Downloads the chapters [chapterIds] of the novel [novelId], at most 15 of them: the action of a library update's
 * notification, which offers it only up to that many, [Downloader.CHAPTERS_PER_SOURCE_QUEUE_WARNING_THRESHOLD].
 */
suspend fun DownloadManager.downloadChapters(novelId: Long, chapterIds: List<Long>) {
    val novel = lookups.novels.getNovelOrNull(novelId) ?: return
    val wanted = chapterIds.take(Downloader.CHAPTERS_PER_SOURCE_QUEUE_WARNING_THRESHOLD).toHashSet()
    val chapters = lookups.chapters.getChaptersByNovelId(novelId).filter { it.id in wanted }

    downloadChapters(novel, chapters)
}

/** Mihon's rule: a novel of an excluded category keeps its unread chapters, and bookmarks stay unless allowed. */
internal suspend fun DownloadManager.getChaptersToDelete(chapters: List<Chapter>, novel: Novel): List<Chapter> {
    val preferences = lookups.preferences
    val removable = lookups.allCategories().filterOf(emptySet(), preferences.removeExcludeCategories.get())
    val own = lookups.categories.getCategoriesByNovelId(novel.id).map { it.id }
    val byCategory = if (removable.accepts(own)) chapters else chapters.filterNot { it.read }

    return if (preferences.removeBookmarkedChapters.get()) byCategory else byCategory.filterNot { it.bookmark }
}

internal suspend fun DownloadManager.downloadFromChapterId(chapterId: Long): Download? {
    val chapter = lookups.chapters.getChapterById(chapterId)
    val novel = chapter?.let { lookups.novels.getNovelOrNull(it.novelId) }
    val source = novel?.let { lookups.sources.sourceOf(it) }

    return if (chapter == null || novel == null || source == null) null else Download(source, novel, chapter)
}
