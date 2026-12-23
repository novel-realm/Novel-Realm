// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, the queue of app/src/main/java/eu/kanade/tachiyomi/data/download/Downloader.kt
// (queueState, addAllToQueue, removeFromQueue, removeFromQueueIf, internalClearQueue and the body of updateQueue).
// Modified for Novel Realm: split out of the downloader to fit the repository's limits; every edit takes one lock, so
// the stored queue of the profile follows the edits in their order.
package com.novelrealm.mobile.core.data.download.queue

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The chapters to download, in order, kept in the profile's [store] as they change. */
class DownloadQueue(private val store: DownloadStore) {

    private val state = MutableStateFlow<List<Download>>(emptyList())
    private val mutex = Mutex()

    val queueState: StateFlow<List<Download>> = state.asStateFlow()

    /** Adds the [downloads] not queued yet at the end, and returns them. */
    suspend fun addAll(downloads: List<Download>): List<Download> = mutex.withLock {
        // Callers filter off the queue's lock, so a chapter may have been queued in the meantime
        val queuedChapterIds = state.value.mapTo(HashSet()) { it.chapter.id }
        val toAdd = downloads.filter { it.chapter.id !in queuedChapterIds }.distinctBy { it.chapter.id }

        toAdd.forEach { it.status = Download.State.QUEUE }
        state.value += toAdd
        store.addAll(toAdd)

        toAdd
    }

    /** Removes the downloads [predicate] picks; those still waiting or running are not downloaded any more. */
    suspend fun removeIf(predicate: (Download) -> Boolean) = mutex.withLock {
        val (removed, kept) = state.value.partition(predicate)

        removed.forEach(::forget)
        state.value = kept
        store.removeAll(removed)
    }

    /**
     * Replaces the queue with what [transform] makes of it, in one edit, so no edit made meanwhile is lost. Emptied, it
     * is cleared whole, the stored chapters whose source is missing included.
     */
    suspend fun update(transform: (List<Download>) -> List<Download>) = mutex.withLock {
        val downloads = transform(state.value).distinctBy { it.chapter.id }
        val kept = downloads.mapTo(HashSet()) { it.chapter.id }
        val removed = state.value.filter { it.chapter.id !in kept }

        removed.forEach(::forget)
        downloads.forEach { it.status = Download.State.QUEUE }
        state.value = downloads

        if (downloads.isEmpty()) store.clear() else store.reorder(downloads, removed)
    }

    /** The queued chapters the store holds no more, each time some are: they were deleted from the profile. */
    fun lost(): Flow<Set<Long>> = store.chapterIds().map {
        mutex.withLock {
            // Read again: an edit made since the store told its change may have added chapters
            val stored = store.restore().mapTo(HashSet()) { it.chapterId }

            state.value.map { it.chapter.id }.filterTo(HashSet()) { it !in stored }
        }
    }.filter { it.isNotEmpty() }

    /** Puts back the [stored] downloads, which the store already holds, before those queued in the meantime. */
    suspend fun restore(stored: List<Download>) = mutex.withLock {
        val queuedChapterIds = state.value.mapTo(HashSet()) { it.chapter.id }

        val toRestore = stored.filter { it.chapter.id !in queuedChapterIds }

        toRestore.forEach { it.status = Download.State.QUEUE }
        state.value = toRestore + state.value
    }

    /** Forgets the queue of a profile that closes, which its store keeps. */
    suspend fun release() = mutex.withLock {
        state.value.forEach(::forget)
        state.value = emptyList()
    }

    /** Sets the downloads running to [to]: back in line on a pause, in error when the downloader stops. */
    fun interrupt(to: Download.State) {
        state.value.filter { it.status == Download.State.DOWNLOADING }.forEach { it.status = to }
    }

    private fun forget(download: Download) {
        if (download.status == Download.State.DOWNLOADING || download.status == Download.State.QUEUE) {
            download.status = Download.State.NOT_DOWNLOADED
        }
    }
}
