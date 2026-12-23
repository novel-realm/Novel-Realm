// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/reader/ReaderViewModel.kt
// (downloadNextChapters, deleteChapterIfNeeded, enqueueDeleteReadChapters, cancelQueuedDownloads and the
// chapterToDownload onCleared queues again).
// Modified for Novel Realm: the part of Mihon's reader view model that tells the downloads when, apart from its state;
// the share of the text read in place of the page number; the chapters chosen by the downloads' ReaderDownloads,
// the duplicates of a chapter read deleted with it.
package com.novelrealm.mobile.feature.reader.session

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chaptertext.ReaderProgressRepository
import com.novelrealm.mobile.core.data.novel.Novel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * When the reader asks the downloads, as Mihon's: ahead as the member reads past a quarter of a chapter, the downloads
 * checking on the files that it and the next one are downloaded, and a deletion once a chapter is finished. A chapter
 * opened while queued leaves the queue, and is queued again first when the reader closes before it is read.
 */
class ReaderDownloadHooks(private val repository: ReaderProgressRepository, private val scope: CoroutineScope) {

    // A chapter id names a row of the profile open when the reader opened, and of no other
    private val generation = repository.generation()

    // Read and written on the repository's queue only: the reader may close while its chapter still leaves the queue
    private var chapterToDownload: Long? = null

    /** Mihon's cancelQueuedDownloads, as a chapter opens: the site is not asked twice for the text on the screen. */
    fun onChapterOpened(chapterId: Long) {
        repository.launch(generation) { chapterToDownload = chapterId.takeIf { downloads.cancelQueued(it) } }
    }

    /** The chapter taken out of the queue and not read through goes back first, as the reader closes. */
    fun onClosed() {
        repository.launch(generation) { chapterToDownload?.let { downloads.queueFirst(it) } }
    }

    /**
     * Mihon's downloadNextChapters, called each time the member reads on: the chapter after [current], [next], may
     * have been downloading still the time before.
     */
    fun downloadNextChapters(novel: Novel, current: Chapter, next: Chapter) {
        scope.launch { repository.downloads.downloadAhead(novel, current, next) }
    }

    /** Mihon's deletion after reading: the chapter the slots behind [finished], if read, once [finished] is. */
    fun deleteChapterIfNeeded(novel: Novel, finished: Chapter, chapters: List<Chapter>) {
        if (repository.preferences.download.removeAfterReadSlots.get() == -1) return

        repository.launch(generation) {
            // A chapter read through needs no download
            chapterToDownload = null
            downloads.deleteAfterRead(novel, chapters, finished)
        }
    }

    /** Mihon's deletion as the reader finishes: the chapters kept to delete go, after the writes queued before. */
    fun deletePending() {
        repository.launch { downloads.deletePending() }
    }
}
