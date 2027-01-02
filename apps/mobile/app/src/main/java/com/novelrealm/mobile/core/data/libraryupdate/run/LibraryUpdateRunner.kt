// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/data/library/LibraryUpdateWorker.kt.
// Modified for Novel Realm: the per-source loop of updateChapterList apart from WorkManager; it stops once another
// profile opens; the chapters the server step announced for a novel join those its site gave.
package com.novelrealm.mobile.core.data.libraryupdate.run

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.libraryupdate.progress.ProgressTracker
import com.novelrealm.mobile.core.data.novel.LibraryNovel
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novelchange.RemoteFetch
import com.novelrealm.mobile.core.data.novelchange.RemoteNovelUpdate
import com.novelrealm.mobile.core.data.novelsource.NovelSite
import com.novelrealm.mobile.core.data.source.catalogue.NoChaptersException
import com.novelrealm.mobile.core.data.source.catalogue.Source
import com.novelrealm.mobile.core.sitenetwork.checks.Unattended
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Mihon's limit: five sources checked at once, one novel at a time within each. */
private const val PARALLEL_SOURCES = 5

/** What the loop reads and writes of a novel: its row, its site, and the site's details and chapters. */
class RunnerParts(
    val getNovel: suspend (Long) -> Novel?,
    val siteOf: suspend (Novel) -> NovelSite,
    val fetch: suspend (RemoteFetch) -> RemoteNovelUpdate,
)

/**
 * What a run asks of the loop: whether the details are refreshed, and the chapters, as the progress goes, while the
 * profile it started in stays open.
 */
class RunnerInput(
    val fetchDetails: Boolean,
    val progress: UpdateProgress,
    val fetchChapters: Boolean = true,
    val stillOpen: () -> Boolean = { true },
)

/**
 * The per-source loop of Mihon's library update: the queue grouped by source, the largest first, five sources at
 * once and one novel at a time per source, the favorite checked again before each novel, every novel asked of its
 * site. It stops once another profile opens.
 */
class LibraryUpdateRunner(private val parts: RunnerParts) {

    suspend fun run(queue: List<LibraryNovel>, input: RunnerInput): UpdateReport {
        val semaphore = Semaphore(PARALLEL_SOURCES)
        val loop = Loop(queue.size, input)

        withContext(Unattended) {
            queue.groupBy { it.novel.source }.values
                .sortedByDescending { it.size }
                .map { inSource ->
                    async {
                        semaphore.withPermit { inSource.forEach { loop.check(it.novel) } }
                    }
                }
                .awaitAll()
        }

        return loop.report()
    }

    private inner class Loop(total: Int, private val input: RunnerInput) {
        private val updated = CopyOnWriteArrayList<UpdatedNovel>()
        private val failures = CopyOnWriteArrayList<UpdateFailure>()
        private val tracker = ProgressTracker(total, input.progress)

        fun report() = UpdateReport(updated.toList(), failures.toList(), tracker.completed - failures.size)

        suspend fun check(queued: Novel) = coroutineScope {
            ensureActive()

            if (!input.stillOpen()) return@coroutineScope

            // Don't continue to update if the novel left the library meanwhile
            val novel = parts.getNovel(queued.id)?.takeIf { it.favorite } ?: return@coroutineScope

            tracker.start(novel.id, novel.title)
            update(novel)
            ensureActive()
            tracker.finish(novel.id)
        }

        private suspend fun update(novel: Novel) {
            val site = parts.siteOf(novel)
            val source = site.source ?: return fail(novel, site, UpdateError.SourceNotFound)
            val outcome = runCatching { fetch(novel, source).sortedByDescending { it.sourceOrder } }
            val error = outcome.exceptionOrNull()

            if (error is CancellationException) throw error

            if (error != null) return fail(novel, site, if (error is NoChaptersException) UpdateError.NoChapters
                else UpdateError.Site(error))

            val chapters = outcome.getOrThrow()

            if (chapters.isNotEmpty()) updated.add(UpdatedNovel(novel, chapters))
        }

        private suspend fun fetch(novel: Novel, source: Source): List<Chapter> {
            val update = parts.fetch(RemoteFetch(novel, source, input.fetchDetails, input.fetchChapters,
                manualFetch = !input.fetchChapters))

            return if (update.novel.favorite) update.newChapters else emptyList()
        }

        private fun fail(novel: Novel, site: NovelSite, error: UpdateError) {
            failures.add(UpdateFailure(novel, site.name ?: novel.source.toString(), error))
        }
    }
}
