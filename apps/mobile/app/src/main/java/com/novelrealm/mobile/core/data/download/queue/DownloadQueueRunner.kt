// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, launchDownloaderJob, launchSourceJob and launchDownloadJob of
// app/src/main/java/eu/kanade/tachiyomi/data/download/Downloader.kt.
// Modified for Novel Realm: a chapter is one request, so a source downloads its chapters one after the other with no
// page slots to share; a chapter whose site asked the app to wait holds its source until the wait ends; the run tells
// the downloader when a chapter ends instead of taking its lock itself.
package com.novelrealm.mobile.core.data.download.queue

import com.novelrealm.mobile.core.data.download.files.ChapterDownloadWriter
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext

/** How a chapter's job ended, for the downloader to stop when nothing is left or when the run broke. */
fun interface DownloadJobEnd {
    suspend fun onJobEnd(owner: Job, broken: Boolean)
}

/** What a run reads: the queue, how many sources download at once, and the clock the sites' waits are counted on. */
class DownloadRunInput(
    val queue: DownloadQueue,
    val parallelSources: Flow<Int>,
    val now: () -> Long = System::currentTimeMillis,
)

/** Downloads the queue, several sources at once and the chapters of each source one after the other. */
class DownloadQueueRunner(
    private val scope: CoroutineScope,
    private val input: DownloadRunInput,
    private val writer: ChapterDownloadWriter,
    private val notifier: DownloadNotifierBridge,
    private val io: CoroutineContext,
) {
    // Kept when cancelled, so the next run of the same profile can wait for it to finish
    @Volatile
    private var job: Job? = null

    val isRunning: Boolean get() = job?.isActive == true

    /** Starts a run, which tells [end] as each chapter ends; nothing happens while one is running. */
    fun launch(end: DownloadJobEnd) {
        if (isRunning) return

        val previous = job

        job = scope.launch {
            // A cancelled run can still be writing the chapter this one would start on.
            withContext(NonCancellable) { previous?.join() }

            val owner = coroutineContext.job
            val sourceJobs = mutableMapOf<Long, Job>()

            supervisorScope {
                activeSources().collect { sources ->
                    sourceJobs.filterKeys { it !in sources }.forEach { (id, sourceJob) ->
                        sourceJob.cancel()
                        sourceJobs.remove(id)
                    }

                    sources.filter { it !in sourceJobs }.forEach { id ->
                        sourceJobs[id] = launch(io) { runSource(id, owner, end) }
                    }
                }
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }

    /** Cancels the run of a profile that closes; the next one, of another profile, does not wait for its site. */
    fun abandon() {
        cancel()
        job = null
    }

    /** The sources whose turn it is, at most the limit, recomputed when a chapter of one fails. */
    private fun activeSources(): Flow<List<Long>> = combine(input.queue.queueState, input.parallelSources) { a, b ->
        a to b
    }.transformLatest { (queue, parallelCount) ->
        while (true) {
            val active = queue.filter { it.status <= Download.State.DOWNLOADING }
                .groupBy { it.source.id }
                .toList()
                .take(parallelCount)
                .map { (_, downloads) -> downloads.first() }

            emit(active.map { it.source.id })

            if (active.isEmpty()) break

            // Suspend until a download of the active sources enters the ERROR state
            combine(active.map(Download::statusFlow)) { states -> Download.State.ERROR in states }.filter { it }.first()
        }
    }.distinctUntilChanged()

    private suspend fun runSource(sourceId: Long, owner: Job, end: DownloadJobEnd) {
        while (true) {
            val download = input.queue.queueState
                .map { queue ->
                    queue.firstOrNull {
                        it.source.id == sourceId &&
                            (it.status == Download.State.QUEUE || it.status == Download.State.DOWNLOADING)
                    }
                }
                .filterNotNull()
                .first()
            val wait = download.waitsUntil - input.now()

            if (wait > 0) delay(wait)

            runChapter(download, owner, end)
        }
    }

    private suspend fun runChapter(download: Download, owner: Job, end: DownloadJobEnd) {
        // Removed from the queue between being picked and starting
        if (download !in input.queue.queueState.value) return

        val outcome = runCatching { writer.downloadChapter(download) }

        outcome.exceptionOrNull()?.let { if (it is CancellationException) throw it }

        // The removal from the queue cancels this source's job once the run sees it, while the stored queue is still
        // being written: the end of the chapter runs whole, or the downloader would never learn it has finished
        withContext(NonCancellable) {
            if (download.status == Download.State.DOWNLOADED) input.queue.removeIf { it == download }

            outcome.exceptionOrNull()?.let {
                download.status = Download.State.ERROR
                notifier.onError(DownloadError(DownloadProblem.UNKNOWN, download, it.message))
            }

            end.onJobEnd(owner, broken = outcome.isFailure)
        }
    }
}
