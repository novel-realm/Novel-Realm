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
// Modified for Novel Realm: one run of doWork apart from WorkManager, for the profile open when it starts; the server
// step of a periodic run beside the per-source loop; the link jobs of the linked novels with new site chapters.
package com.novelrealm.mobile.core.data.libraryupdate.work

import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.category.filterOf
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.library.schedule.FetchDay
import com.novelrealm.mobile.core.data.libraryupdate.run.LibraryUpdateRestrictions
import com.novelrealm.mobile.core.data.libraryupdate.run.LibraryUpdateRunner
import com.novelrealm.mobile.core.data.libraryupdate.run.ManualUpdate
import com.novelrealm.mobile.core.data.libraryupdate.run.RunnerInput
import com.novelrealm.mobile.core.data.libraryupdate.run.ServerFirstStep
import com.novelrealm.mobile.core.data.libraryupdate.run.ServerStepResult
import com.novelrealm.mobile.core.data.libraryupdate.run.UpdateProgress
import com.novelrealm.mobile.core.data.libraryupdate.run.UpdateReport
import com.novelrealm.mobile.core.data.libraryupdate.run.UpdateScope
import com.novelrealm.mobile.core.data.libraryupdate.run.UpdatedNovel
import com.novelrealm.mobile.core.data.novel.LibraryNovel
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.store.getAndSet
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** What one run asks: the periodic run or the member's, the shelf they asked for, the profile they asked it in. */
data class UpdateRequest(val periodic: Boolean, val categoryId: Long? = null, val profile: String? = null)

/** A queue can warn about a large source, and for a manual run it also tells the screen what will be checked. */
class QueueFeedback(
    val manual: suspend (ManualUpdate) -> Unit = {},
    val warnSize: (Collection<Int>) -> Unit = {},
)

/** What a run tells the member and the other jobs: the notifications, the downloads, the link lane, the log. */
class JobOutputs(
    val progress: UpdateProgress,
    val announce: suspend (UpdateReport, String) -> Unit,
    val download: suspend (List<UpdatedNovel>) -> Unit,
    val requestLinks: suspend (List<Long>) -> Unit,
    val feedback: QueueFeedback,
    val log: (String) -> Unit = {},
)

/** The profile a run started in, by the name its notifications carry and the generation of its database. */
data class RunProfile(val name: String, val generation: Long)

/** What a run reads: the profile open, the library, the novels, whether a member is signed in, the server step. */
class JobInputs(
    val profile: suspend () -> RunProfile,
    val isCurrent: (Long) -> Boolean,
    val library: suspend () -> List<LibraryNovel>,
    val getNovel: suspend (Long) -> Novel?,
    val signedIn: () -> Boolean,
    val serverStep: ServerFirstStep,
)

/**
 * One run of Mihon's library update: the queue the settings and the restrictions leave, then the sources checked
 * five at a time, and beside them, on a periodic run with a member signed in, the server step. What both found is
 * announced together, queued for download as the settings say, and the linked novels with new site chapters are
 * reported to the server.
 */
class LibraryUpdateJob(
    private val inputs: JobInputs,
    private val runner: LibraryUpdateRunner,
    private val preferences: LibraryPreferences,
    private val outputs: JobOutputs,
    private val categories: suspend () -> List<Category>,
) {

    suspend fun run(request: UpdateRequest, clock: Clock = Clock.System) {
        val profile = inputs.profile()

        if (request.profile != null && request.profile != profile.name) return

        preferences.lastUpdatedTimestamp.set(clock.now().toEpochMilliseconds())

        val (queue, skipped) = LibraryUpdateRestrictions.queue(inputs.library(), scopeOf(request))

        if (!inputs.isCurrent(profile.generation)) return

        val manual = if (request.periodic) null else ManualUpdate(request.categoryId, queue.size, skipped)

        manual?.let { outputs.feedback.manual(it) }

        outputs.feedback.warnSize(queue.groupingBy { it.novel.source }.eachCount().values)

        val (report, step) = fetch(queue, profile, withServer = request.periodic && inputs.signedIn())

        step?.let { outputs.log("server step: ${it.editions} editions, ${it.elapsed}, answered ${it.answered}") }

        // Another profile opened meanwhile: these ids are not its own
        if (inputs.isCurrent(profile.generation)) {
            publish(profile, report, step)

            if (manual != null && queue.isNotEmpty() && inputs.isCurrent(profile.generation)) {
                outputs.feedback.manual(manual.finished(report))
            }
        }
    }

    private suspend fun publish(profile: RunProfile, report: UpdateReport, step: ServerStepResult?) {
        val announced = report.copy(updated = merged(report.updated, step))

        outputs.announce(announced, profile.name)
        outputs.download(announced.updated)

        // The settings follow the session: the count of this account never reaches those of the next
        if (!inputs.isCurrent(profile.generation)) return

        preferences.newUpdatesCount.getAndSet { it + announced.updated.sumOf { novel -> novel.chapters.size } }

        if (inputs.signedIn()) outputs.requestLinks(report.updated.map { it.novel.id })
    }

    private suspend fun fetch(queue: List<LibraryNovel>, profile: RunProfile, withServer: Boolean) = coroutineScope {
        val server = if (withServer) async {
            inputs.serverStep.run(queue.mapTo(HashSet()) { it.novel.id })
        } else null

        val report = runner.run(queue, RunnerInput(preferences.autoUpdateMetadata.get(), outputs.progress,
            stillOpen = { inputs.isCurrent(profile.generation) }))

        report to server?.await()
    }

    private suspend fun scopeOf(request: UpdateRequest): UpdateScope = UpdateScope(
        categoryId = request.categoryId,
        shelves = categories().filterOf(preferences.updateCategories.get(), preferences.updateCategoriesExclude.get()),
        restrictions = preferences.autoUpdateNovelRestrictions.get(),
        windowEnd = Instant.fromEpochMilliseconds(FetchDay.now().window.endInclusive.toEpochMilli()),
    )

    // The server's chapters of a novel join those its site gave, each once
    private suspend fun merged(site: List<UpdatedNovel>, step: ServerStepResult?): List<UpdatedNovel> {
        val fromServer = step?.announced.orEmpty()
        val bySite = site.associateBy { it.novel.id }
        val joined = site.map { updated ->
            updated.copy(chapters = union(updated.chapters, fromServer[updated.novel.id]))
        }

        val serverOnly = fromServer.filterKeys { it !in bySite }.mapNotNull { (novelId, chapters) ->
            inputs.getNovel(novelId)?.takeIf { it.favorite }?.let { UpdatedNovel(it, chapters) }
        }

        return joined + serverOnly
    }

    private fun union(site: List<Chapter>, server: List<Chapter>?): List<Chapter> =
        if (server == null) site else (site + server).distinctBy { it.id }
}
