// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/data/download/DownloadStore.kt.
// Modified for Novel Realm: the queue is the download_queue table of the profile's database instead of a preference
// file, its order a column instead of a counter; the restore returns the chapters by id, which the downloader turns
// into downloads, and leaves the table as it is; a new order moves the rows instead of clearing the table, which also
// holds the chapters whose source is missing; the stored chapters are followed, their rows going with the chapters'.
package com.novelrealm.mobile.core.data.download.queue

import app.cash.sqldelight.async.coroutines.awaitAsList
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** A chapter of the stored queue: its id and its novel's, in the order of the queue. */
data class StoredDownload(val novelId: Long, val chapterId: Long)

/** Turns stored chapters into downloads, leaving out those whose chapter, novel or source is gone. */
fun interface DownloadResolver {
    suspend fun resolve(stored: List<StoredDownload>): List<Download>
}

/** Keeps the queue of the open profile across restarts of the app, in the table of its database. */
class DownloadStore(private val handler: DatabaseHandler) {

    /** Adds [downloads] at the end of the stored queue; a chapter stored already keeps its place. */
    suspend fun addAll(downloads: List<Download>) {
        if (downloads.isEmpty()) return

        handler.write {
            downloads.forEach { database.download_queueQueries.enqueue(it.chapter.id) }
        }
    }

    suspend fun removeAll(downloads: List<Download>) {
        if (downloads.isEmpty()) return

        handler.write { database.download_queueQueries.remove(downloads.map { it.chapter.id }) }
    }

    suspend fun clear() {
        handler.write { database.download_queueQueries.clear() }
    }

    /** Stores the order of [downloads] and takes [removed] out, leaving any other stored chapter where it is. */
    suspend fun reorder(downloads: List<Download>, removed: List<Download>) {
        handler.write {
            database.download_queueQueries.remove(removed.map { it.chapter.id })
            downloads.forEachIndexed { position, download ->
                database.download_queueQueries.enqueue(download.chapter.id)
                database.download_queueQueries.setPosition(position.toLong(), download.chapter.id)
            }
        }
    }

    /** The stored chapters, each time they change: a chapter whose row is deleted leaves the queue with it. */
    fun chapterIds(): Flow<Set<Long>> = handler.subscribeToList { download_queueQueries.getQueue() }
        .map { rows -> rows.mapTo(HashSet()) { it.chapter_id } }
        .distinctUntilChanged()

    /** The stored queue, in its order. It should be read off the main thread, as every call of the handler is. */
    suspend fun restore(): List<StoredDownload> = handler.await {
        download_queueQueries.getQueue().awaitAsList().map { StoredDownload(it.novel_id, it.chapter_id) }
    }
}
