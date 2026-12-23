// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, downloadNextChapters, cancelQueuedDownloads, deleteChapterIfNeeded and
// deletePendingChapters of app/src/main/java/eu/kanade/tachiyomi/ui/reader/ReaderViewModel.kt.
// Modified for Novel Realm: out of the reader's view model, which calls them through its download hooks; a chapter is
// downloaded when the cache says so, there being no page loader to ask; the chapter just finished counts as read.
package com.novelrealm.mobile.core.data.download.manager

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.history.GetNextChapters
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.preference.library.LibraryPreferences

/** What the reader asks of the downloads as the member reads: download ahead, and delete what is read. */
class ReaderDownloads(
    private val downloadManager: DownloadManager,
    private val deleteDownload: DeleteDownload,
    private val getNextChapters: GetNextChapters,
    private val libraryPreferences: LibraryPreferences,
) {

    /**
     * Downloads the chapters after [next], as many as the settings ask; the reader calls it as the member reads past a
     * quarter of [current]. As Mihon, only when [current] and [next] are downloaded already; nothing follows a [next]
     * the site removed.
     */
    suspend fun downloadAhead(novel: Novel, current: Chapter, next: Chapter?) {
        val amount = downloadManager.lookups.preferences.autoDownloadWhileReading.get()
        val from = next?.takeIf {
            amount > 0 && it.removedAt == null && downloadManager.isChapterDownloaded(current.url, novel) &&
                downloadManager.isChapterDownloaded(it.url, novel)
        } ?: return

        downloadManager.downloadChapters(novel, getNextChapters.await(novel.id, from.id).take(amount))
    }

    /** Takes [chapterId], opened in the reader, out of the queue; returns its download when it was queued. */
    suspend fun cancelQueued(chapterId: Long): Download? =
        downloadManager.queueState.value.find { it.chapter.id == chapterId }?.also {
            downloadManager.cancelQueuedDownloads(listOf(it))
        }

    /** Mihon's addDownloadsToStartOfQueue: [chapterId], left unread by the reader, queued first again. */
    suspend fun queueFirst(chapterId: Long) = downloadManager.startDownloadNow(chapterId)

    /**
     * Keeps to delete, as [finished] is read through, the chapter as many places before it in [chapters] (the reader's
     * order) as the settings say, with its duplicates when the library marks them read along. The row of the chapter is
     * read again: the reader's list does not follow the bookmarks set since it opened.
     */
    suspend fun deleteAfterRead(novel: Novel, chapters: List<Chapter>, finished: Chapter) {
        val slots = downloadManager.lookups.preferences.removeAfterReadSlots.get()
        val listed = chapters.getOrNull(chapters.indexOfFirst { it.id == finished.id } - slots)
            ?.takeIf { slots >= 0 && (it.id == finished.id || it.read) }
            ?: return
        val toDelete = downloadManager.lookups.chapters.getChapterById(listed.id) ?: listed
        val markDuplicateAsRead = libraryPreferences.markDuplicateReadChapterAsRead.get()
            .contains(LibraryPreferences.MARK_DUPLICATE_CHAPTER_READ_EXISTING)
        val duplicates = if (markDuplicateAsRead && toDelete.isRecognizedNumber) {
            downloadManager.lookups.chapters.getChaptersByNovelId(novel.id)
                .filter { it.id != toDelete.id && it.isRecognizedNumber && it.chapterNumber == toDelete.chapterNumber }
                .map { it.copy(read = true) }
        } else {
            emptyList()
        }

        deleteDownload.enqueue(listOf(toDelete.copy(read = true)) + duplicates, novel)
    }

    /** Deletes what the reader kept to delete, as it closes. */
    suspend fun deletePending() = deleteDownload.deletePending()
}
