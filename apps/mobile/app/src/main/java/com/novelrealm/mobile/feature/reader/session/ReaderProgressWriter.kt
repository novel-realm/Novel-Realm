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
// (updateChapterProgress, updateChapterProgressOnComplete, restartReadTimer, flushReadTimer, updateHistory).
// Modified for Novel Realm: the part of Mihon's reader view model that writes, apart from its state; the paragraph and
// its share in place of the page; the finish through FinishChapter, the reader's only way to set its time; the writes
// queued by ReaderProgressRepository, so that they land in order after the reader closes, in the profile it opened in;
// the number of paragraphs of a chapter shown kept for its rows; the time read measured apart from the clock of the
// phone, which may be set while the member reads, and, unlike Mihon by the choice of the owner, only while the page
// moves and no panel covers it (ReadTimer).
package com.novelrealm.mobile.feature.reader.session

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.chaptertext.ReaderProgressRepository
import com.novelrealm.mobile.core.data.history.HistoryUpdate
import com.novelrealm.mobile.core.ui.readertext.readerBlocks
import com.novelrealm.mobile.feature.reader.chapter.ReaderAction
import com.novelrealm.mobile.feature.reader.readtime.ReadTimer
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Mihon's delay between the reader settling and its position written. */
private val PROGRESS_SAVE_DELAY = 2.seconds

/**
 * What the reader records of a reading, at Mihon's cadence: the position 2 s after the reader settles, the finish at
 * once, a bookmark, and the time read on each pause and change of chapter. Incognito, the reader records no position,
 * finish or history. [scope] holds the position waiting, which a close writes at once. Every write belongs to the
 * profile open when the reader opened: one made after a switch of profile is dropped.
 */
class ReaderProgressWriter(
    private val repository: ReaderProgressRepository,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
    private val readTimer: ReadTimer = ReadTimer(),
) {

    private val generation = repository.generation()
    private var pendingSave: Job? = null
    private var pending: Pair<Long, ChapterPosition>? = null

    /** Writes [position] for [chapterId] once the reader stayed on it [PROGRESS_SAVE_DELAY]. */
    fun savePosition(chapterId: Long, position: ChapterPosition) {
        if (repository.incognito) return

        pendingSave?.cancel()
        pending = chapterId to position
        pendingSave = scope.launch {
            delay(PROGRESS_SAVE_DELAY)
            flushPosition()
        }
    }

    /** Writes the position waiting at once, as the reader leaves its chapter or the screen. */
    fun flushPosition() {
        pendingSave?.cancel()
        pendingSave = null

        val (chapterId, position) = pending ?: return

        pending = null

        if (repository.incognito) return
        repository.launch(generation) { savePosition(chapterId, position) }
    }

    /**
     * Mihon's progress on complete: [chapter] finished at [position], at once, and the chapters of [chapters] of the
     * same number marked read when the member asked for it.
     */
    fun finish(chapter: Chapter, position: ChapterPosition, chapters: List<Chapter>) {
        if (repository.incognito) return

        pendingSave?.cancel()
        pendingSave = null
        pending = null
        repository.launch(generation) {
            savePosition(chapter.id, position)
            finish(chapter.id)
            markDuplicatesRead(chapter, chapters)
        }
    }

    /**
     * Keeps the number of paragraphs of [chapter], shown with [content], when it differs from the one kept: the share
     * read of its row and of its update comes from it.
     */
    fun keepBlockCount(chapter: Chapter, content: String) {
        val blockCount = readerBlocks(content).size.toLong()

        if (chapter.blockCount != blockCount) repository.launch(generation) { setBlockCount(chapter.id, blockCount) }
    }

    fun setBookmark(chapterId: Long, bookmark: Boolean) {
        repository.launch(generation) { setBookmark(chapterId, bookmark) }
    }

    fun restartReadTimer() = readTimer.start()

    fun readTime(action: ReaderAction.ReadTime) = when (action) {
        ReaderAction.Resumed -> restartReadTimer()
        ReaderAction.Moved -> readTimer.onMoved()
        is ReaderAction.Covered -> readTimer.onCovered(action.covered)
    }

    /** Adds the time read since the timer started to the history of [chapterId], and stops the timer. */
    fun flushReadTimer(chapterId: Long) {
        val sessionReadDuration = readTimer.stop()?.inWholeMilliseconds ?: return

        if (repository.incognito) return

        val endTime = clock.now()

        repository.launch(generation) { saveHistory(HistoryUpdate(chapterId, endTime, sessionReadDuration)) }
    }
}
