// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, the state and the sort of app/src/main/java/eu/kanade/tachiyomi/ui/download/
// DownloadQueueScreenModel.kt and DownloadQueueScreen.kt.
// Modified for Novel Realm: one list rather than a list per source; a row is a value the screen draws, with the time
// the chapter's site asked the queue to wait until.
package com.novelrealm.mobile.feature.download.queue

import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.download.queue.DownloadWarning
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.novel.chapterDisplayTitle

/** The orders of Mihon's sort menu: by date of publication, newest or oldest first, or by chapter number. */
enum class QueueSort { NEWEST, OLDEST, NUMBER_ASCENDING, NUMBER_DESCENDING }

/** A chapter of the queue as its row shows it; [waitsUntil] is when its site lets the queue ask again, 0 if never. */
data class QueueRow(
    val chapterId: Long,
    val novelId: Long,
    val novelTitle: String,
    val chapterTitle: UiText,
    val chapterNumber: Double,
    val dateUpload: Long,
    val state: Download.State,
    val waitsUntil: Long,
)

data class DownloadQueueUiState(
    val rows: List<QueueRow> = emptyList(),
    /** Whether the downloader runs now: the button then pauses, and resumes otherwise, as Mihon's. */
    val running: Boolean = false,
    val waiting: DownloadWarning? = null,
) {
    val isEmpty: Boolean get() = rows.isEmpty()
}

/** The ids of the queue in the order [sort] gives. */
fun List<QueueRow>.sortedFor(sort: QueueSort): List<Long> = when (sort) {
    QueueSort.NEWEST -> sortedByDescending { it.dateUpload }
    QueueSort.OLDEST -> sortedBy { it.dateUpload }
    QueueSort.NUMBER_ASCENDING -> sortedBy { it.chapterNumber }
    QueueSort.NUMBER_DESCENDING -> sortedByDescending { it.chapterNumber }
}.map { it.chapterId }

internal fun Download.toRow(): QueueRow = QueueRow(chapter.id, novel.id, novel.title,
    chapterDisplayTitle(chapter.name, chapter.chapterNumber), chapter.chapterNumber,
    chapter.dateUpload?.toEpochMilliseconds() ?: 0L, status, waitsUntil)
