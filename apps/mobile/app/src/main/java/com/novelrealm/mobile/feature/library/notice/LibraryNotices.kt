// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/library/LibraryTab.kt (the
// snackbars of the resume button and of the random pick).
// Modified for Novel Realm to hold notices as values the screen shows and acknowledges.
package com.novelrealm.mobile.feature.library.notice

import com.novelrealm.mobile.core.data.library.shelf.LibraryShelfRepository
import com.novelrealm.mobile.core.data.novel.Novel
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A message at the foot of the library, by its [id]. */
sealed interface LibraryNotice {
    val id: String

    data class NoNextChapter(override val id: String) : LibraryNotice

    data class NoNovels(override val id: String) : LibraryNotice
}

/** What the screen shows once, then acknowledges: the notices at its foot and the chapter a resume found. */
data class LibraryOutcome(val notices: List<LibraryNotice> = emptyList(), val chapterToOpen: Long? = null)

/** The notices of the library and the chapter its resume button opens, each written in [scope]. */
class LibraryNotices(
    private val scope: CoroutineScope,
    private val repository: LibraryShelfRepository,
) {

    private val current = MutableStateFlow(LibraryOutcome())

    val outcome: StateFlow<LibraryOutcome> = current.asStateFlow()

    fun end(id: String) {
        current.update { outcome -> outcome.copy(notices = outcome.notices.filterNot { it.id == id }) }
    }

    fun continueReading(novel: Novel) {
        scope.launch {
            val chapterId = repository.nextUnreadChapter(novel)

            if (chapterId == null) notify(LibraryNotice.NoNextChapter(newId()))
            else current.update { it.copy(chapterToOpen = chapterId) }
        }
    }

    fun chapterOpened() {
        current.update { it.copy(chapterToOpen = null) }
    }

    fun nothingToPick() {
        notify(LibraryNotice.NoNovels(newId()))
    }

    private fun notify(notice: LibraryNotice) {
        current.update { it.copy(notices = it.notices + notice) }
    }

    private fun newId(): String = UUID.randomUUID().toString()
}
