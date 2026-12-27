// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/domain/download/interactor/DeleteDownload.kt,
// with the deletion after marking read of app/src/main/java/eu/kanade/domain/chapter/interactor/SetReadStatus.kt, and
// enqueueChaptersToDelete, deletePendingChapters and getChaptersToDelete of app/src/main/java/eu/kanade/tachiyomi/data/
// download/DownloadManager.kt.
// Modified for Novel Realm: manga renamed novel; the files need no source to be found; the deletion after marking read
// is the hook SetReadStatus calls, so the chapters come with their new mark, which excludes them; the categories a
// member excludes are named by uuid, the default one by "0" as in Mihon; the settings are applied again as the pending
// chapters are deleted; a chapter another account of the phone has still to read keeps its file.
package com.novelrealm.mobile.core.data.download.manager

import com.novelrealm.mobile.core.data.category.filterOf
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chaptermark.MarkedReadHook
import com.novelrealm.mobile.core.data.novel.Novel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Which downloads an account of this phone still holds, their files being shared by all the accounts. */
fun interface HeldDownloads {

    /**
     * Those of [chapterUrls], of the novel at [novelUrl] on [sourceId], that at least one account has not read, or that
     * another account than the one open has bookmarked.
     */
    suspend fun of(sourceId: Long, novelUrl: String, chapterUrls: List<String>): Set<String>
}

/**
 * The downloads the app deletes without being asked: those of the chapters marked read, and those the reader is done
 * with, as it closes. The settings keep the bookmarks and the excluded categories, and [held] what another account
 * has still to read or has bookmarked.
 */
class DeleteDownload(
    private val downloadManager: DownloadManager,
    private val held: HeldDownloads,
) : MarkedReadHook {

    private val lookups get() = downloadManager.lookups

    /**
     * As Mihon's SetReadStatus: the downloads of chapters marked read go when the settings say so; leaving the screen
     * that marked them does not stop it.
     */
    override suspend fun onMarkedRead(chapters: List<Chapter>) {
        if (!lookups.preferences.removeAfterMarkedAsRead.get()) return

        withContext(NonCancellable) {
            chapters.groupBy { it.novelId }.forEach { (novelId, novelChapters) ->
                lookups.novels.getNovelOrNull(novelId)?.let { deleteRead(it, novelChapters) }
            }
        }
    }

    /** Keeps the downloads of [chapters] of [novel] to delete when the reader closes, as the settings allow. */
    suspend fun enqueue(chapters: List<Chapter>, novel: Novel) {
        downloadManager.pendingDeleter.addChapters(getChaptersToDelete(chapters, novel), novel)
    }

    /** Deletes the downloads kept to delete, as the reader closes, but those the settings keep since. */
    suspend fun deletePending() {
        downloadManager.pendingDeleter.getPendingChapters().forEach {
            deleteFiles(it.copy(chapterUrls = it.chapterUrls - getKeptSince(it)))
        }
    }

    private suspend fun deleteRead(novel: Novel, chapters: List<Chapter>) {
        val toDelete = getChaptersToDelete(chapters, novel)

        if (toDelete.isEmpty()) return

        downloadManager.downloader.dequeue(toDelete.mapTo(HashSet()) { it.id })
        deleteFiles(PendingDeletion(novel.source, novel.url, toDelete.map(Chapter::url)))
    }

    private suspend fun deleteFiles(deletion: PendingDeletion) = with(deletion) {
        val left = chapterUrls - held.of(sourceId, novelUrl, chapterUrls)

        if (left.isNotEmpty()) downloadManager.deleteFiles(sourceId, novelUrl, left)
    }

    /**
     * The chapters of [pending] the settings keep now, as after a bookmark set past the end of the text. None when the
     * open profile does not have their novel: the settings let them go when they were added.
     */
    private suspend fun getKeptSince(pending: PendingDeletion): Set<String> {
        val novel = lookups.novels.getNovelByUrlAndSourceId(pending.novelUrl, pending.sourceId) ?: return emptySet()
        val chapters = lookups.chapters.getChaptersByNovelId(novel.id, withRemoved = true)
            .filter { it.url in pending.chapterUrls }

        return (chapters - getChaptersToDelete(chapters, novel).toSet()).map { it.url }.toSet()
    }

    /** Mihon's rule: a novel of an excluded category keeps its read chapters, and bookmarks stay unless allowed. */
    private suspend fun getChaptersToDelete(chapters: List<Chapter>, novel: Novel): List<Chapter> {
        val preferences = lookups.preferences
        val removable = lookups.allCategories().filterOf(emptySet(), preferences.removeExcludeCategories.get())
        val own = lookups.categories.getCategoriesByNovelId(novel.id).map { it.id }
        val byCategory = if (removable.accepts(own)) chapters else chapters.filterNot { it.read }

        return if (preferences.removeBookmarkedChapters.get()) byCategory else byCategory.filterNot { it.bookmark }
    }
}
