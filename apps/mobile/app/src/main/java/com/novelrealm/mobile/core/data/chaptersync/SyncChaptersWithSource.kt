// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/domain/chapter/interactor/
// SyncChaptersWithSource.kt.
// Modified for Novel Realm: manga renamed novel; the list comes page by page from Source.getChapterListUpdates, each
// page written as it arrives, under the novel's write lock, at most one write every pageInterval; only the end of a
// complete list drops, orders and carries over, and a list that fails removes nothing; one time for the whole list,
// and a first complete list, the seed, announces nothing and releases no fetch interval; a dropped chapter that holds
// the member's marks stays with them; the marks carried over are a write of the member's, stamped and synced; no
// scanlator exclusion and no download folder to rename, downloads being named by address; a dropped chapter whose
// text is downloaded stays, removed, so that it still opens on the device.
package com.novelrealm.mobile.core.data.chaptersync

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterListChange
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.library.schedule.FetchDay
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novelchange.UpdateNovel
import com.novelrealm.mobile.core.data.novellookup.toSNovel
import com.novelrealm.mobile.core.data.source.catalogue.Source
import com.novelrealm.mobile.core.data.source.catalogue.getChapterListUpdates
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ChannelResult
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.channels.produce
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A list of [novel]'s chapters to fetch from [source]: [manualFetch] when the member asked for it, and the [day] of
 * the library update that asks, whose window decides whether an unchanged novel's next check moves. [reading] is the
 * chapter whose reader asks for the neighbours the phone lacks: a list completed meanwhile is not asked again, and the
 * chapter stays, removed, when the list drops it.
 */
data class ChapterSyncInput(
    val novel: Novel,
    val source: Source,
    val manualFetch: Boolean = false,
    val day: FetchDay? = null,
    val reading: Long? = null,
)

/** Which of the [chapters] of the novel [novelId] are downloaded, as the download cache answers. */
fun interface DownloadedChapters {
    suspend fun of(novelId: Long, chapters: List<Chapter>): Set<Long>
}

/**
 * How a list is written: no more than one page each [pageInterval], dated by [clock]; a chapter it drops stays,
 * removed, when [downloaded] says its text is on the device.
 */
data class ChapterSyncOptions(
    val libraryPreferences: LibraryPreferences,
    val pageInterval: Duration = 300.milliseconds,
    val clock: Clock = Clock.System,
    val downloaded: DownloadedChapters = DownloadedChapters { _, _ -> emptySet() },
)

/** What one list wrote so far: the chapters of the list it compared, those it added, and whether it changed any. */
private class ChapterSyncRun {
    var written = 0
    val added = mutableListOf<Chapter>()
    var changed = false
}

class SyncChaptersWithSource(
    private val novelRepository: NovelRepository,
    private val chapterListRepository: ChapterListRepository,
    private val updateNovel: UpdateNovel,
    private val locks: NovelWriteLocks,
    private val options: ChapterSyncOptions,
) {

    /**
     * Fetches the novel's chapter list and stores it, and returns the chapters to announce as new. A site that lists
     * none fails with NoChaptersException; a list that fails after some pages keeps them, and removes nothing.
     */
    suspend fun await(input: ChapterSyncInput): List<Chapter> {
        val novel = novelRepository.getNovelById(input.novel.id)

        if (input.reading != null && novel.chapterListCompleteAt != null) return emptyList()

        val context = contextOf(novel)
        val run = ChapterSyncRun()
        var list = emptyList<SChapter>()

        input.source.getChapterListUpdates(novel.toSNovel())
            .onEach { list = it }
            .paced(options.pageInterval)
            .collect { writePage(context, run, it) }

        // A page the pacing let go would otherwise be missing from the complete list
        if (run.written < list.size) writePage(context, run, list)

        val carried = complete(context, run, list, input.reading)
        val announced = if (context.dates.seed) {
            emptyList()
        } else {
            run.added.filterNot { it.read || it.id in carried }
        }

        updateFetchInterval(novel, input, run.changed, foundRelease = announced.isNotEmpty())

        return announced
    }

    private suspend fun contextOf(novel: Novel): ChapterSyncContext {
        val markDuplicateRead = options.libraryPreferences.markDuplicateReadChapterAsRead.get()
            .contains(LibraryPreferences.MARK_DUPLICATE_CHAPTER_READ_NEW)
        val readNumbers = if (markDuplicateRead) {
            chapterListRepository.getAllChaptersByNovelId(novel.id)
                .filter { it.read && it.isRecognizedNumber }
                .mapTo(HashSet()) { it.chapterNumber }
        } else {
            emptySet()
        }

        val dates = ChapterSyncDates.of(novel, options.clock.now())

        // The server may add rows while a list runs, whose end then writes the last update of the novel
        val listedUntil = novel.chapterListCompleteAt?.let { maxOf(it, novel.lastUpdate ?: it) }

        return ChapterSyncContext(novel.id, dates, listedUntil, readNumbers, markDuplicateRead)
    }

    private suspend fun writePage(context: ChapterSyncContext, run: ChapterSyncRun, list: List<SChapter>) {
        val page = list.subList(run.written, list.size).toList()

        if (page.isEmpty()) return

        val added = locks.withLock(context.novelId) {
            val stored = chapterListRepository.getChaptersByUrls(context.novelId, page.map { it.url })
            val change = ChapterListDiff.page(context, page, run.written, stored.associateBy { it.url })

            if (change.isEmpty()) return@withLock emptyList()

            run.changed = true
            chapterListRepository.updateFromRemote(change)
        }

        run.written = list.size
        run.added += added
    }

    /** Writes the end of the complete [list] and returns the ids of the chapters that took a dropped one's marks. */
    private suspend fun complete(context: ChapterSyncContext, run: ChapterSyncRun, list: List<SChapter>,
        reading: Long?): Set<Long> =
        locks.withLock(context.novelId) {
            val rows = chapterListRepository.getAllChaptersByNovelId(context.novelId)
            val complete = CompleteList(list, rows, run.added.mapTo(HashSet()) { it.id })
            val marked = ChapterListDiff.dropped(complete).filter { it.read || it.bookmark }
            val stamps = if (marked.isEmpty()) emptyMap() else chapterListRepository.getMarkStamps(marked.map { it.id })
            val change = keepReadable(rows, ChapterListDiff.complete(context, complete, stamps), reading)

            chapterListRepository.updateFromRemote(change)

            if (change.droppedIds.isNotEmpty() || change.orders.isNotEmpty() || change.listedIds.isNotEmpty()) {
                run.changed = true
            }

            change.carried.mapTo(HashSet()) { it.chapterId }
        }

    /**
     * The dropped chapters whose text is downloaded stay, removed, so that they still open on the device, and so does
     * the one [reading], whose reader is about to write its position and shows its discussion.
     */
    private suspend fun keepReadable(rows: List<Chapter>, change: ChapterListChange, reading: Long?):
        ChapterListChange {
        val droppedIds = change.droppedIds.toHashSet()
        val dropped = rows.filter { it.id in droppedIds }

        if (dropped.isEmpty()) return change

        val kept = options.downloaded.of(dropped.first().novelId, dropped) + setOfNotNull(reading).intersect(droppedIds)

        return change.copy(droppedIds = change.droppedIds - kept, removedIds = change.removedIds + kept)
    }

    private suspend fun updateFetchInterval(novel: Novel, input: ChapterSyncInput, changed: Boolean,
        foundRelease: Boolean) {
        val day = input.day ?: FetchDay.now()

        if (changed) {
            updateNovel.awaitUpdateFetchIntervalAndLastUpdate(novel, day, foundRelease)

            return
        }

        val nextUpdate = novel.nextUpdate?.toEpochMilliseconds()
        val isNextUpdateBeforeWindow = input.day != null &&
            (nextUpdate == null || nextUpdate < input.day.window.start.toEpochMilli())

        if (input.manualFetch || novel.fetchInterval == 0 || isNextUpdateBeforeWindow) {
            updateNovel.awaitUpdateFetchInterval(novel, day)
        }
    }
}

private fun ChapterListChange.isEmpty(): Boolean = added.isEmpty() && updated.isEmpty()

/**
 * The values of this flow, no more than one each [interval]: those that come sooner give way to the newest, and the
 * last one comes as soon as the flow ends. A failure of the flow comes after the values it gave before it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun <T : Any> Flow<T>.paced(interval: Duration): Flow<T> = flow {
    coroutineScope {
        val values = produce(capacity = Channel.CONFLATED) {
            this@paced.catch { channel.close(it) }.collect { send(it) }
        }

        var pending = values.receiveCatching()

        while (pending.isSuccess) {
            emit(pending.getOrThrow())
            pending = values.newestWithin(interval)
        }

        pending.exceptionOrNull()?.let { throw it }
    }
}

/** The newest value that comes within [interval], or else the next one; the end of the channel as soon as it comes. */
private suspend fun <T> ReceiveChannel<T>.newestWithin(interval: Duration): ChannelResult<T> {
    var newest: ChannelResult<T>? = null
    val end = withTimeoutOrNull(interval) {
        var result = receiveCatching()

        while (result.isSuccess) {
            newest = result
            result = receiveCatching()
        }

        result
    }

    return newest ?: end ?: receiveCatching()
}
