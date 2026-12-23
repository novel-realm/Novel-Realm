// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, markUpdatesRead and bookmarkUpdates of
// app/src/main/java/eu/kanade/tachiyomi/ui/updates/UpdatesViewModel.kt.
// Modified for Novel Realm: a view model of its own beside the selection bar; the chapters given by id, those whose
// bookmark is already so left out by the panel; the downloads of a selection grouped by novel there.
package com.novelrealm.mobile.feature.updates.selection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.chapterlookup.GetChapter
import com.novelrealm.mobile.core.data.chaptermark.SetReadStatus
import com.novelrealm.mobile.core.data.chaptermark.UpdateChapter
import com.novelrealm.mobile.core.data.download.listing.ChapterDownloads
import com.novelrealm.mobile.core.data.download.listing.delete
import com.novelrealm.mobile.core.data.download.listing.download
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Marks the chapters selected in Updates read or unread, and bookmarks them, in one local write each; downloads them
 * or deletes their downloads. A change started goes on if the screen closes meanwhile, as Mihon writes these on the
 * scope of the app.
 */
class UpdatesSelectionViewModel(
    private val getChapter: GetChapter,
    private val setReadStatus: SetReadStatus,
    private val updateChapter: UpdateChapter,
    private val downloads: ChapterDownloads,
) : ViewModel() {

    private val state = MutableStateFlow(UpdatesSelectionUiState())

    val uiState: StateFlow<UpdatesSelectionUiState> = state.asStateFlow()

    fun onAction(action: UpdatesSelectionAction) {
        when (action) {
            is UpdatesSelectionAction.MarkRead -> write {
                setReadStatus.await(action.read, action.chapterIds.mapNotNull { getChapter.await(it) })
            }
            is UpdatesSelectionAction.Bookmark -> write {
                updateChapter.awaitAll(action.chapterIds.map { ChapterUpdate(it) { bookmark = action.bookmark } })
            }
            is UpdatesSelectionAction.Download -> write { downloads.download(action.chapterIds, action.retry) }
            is UpdatesSelectionAction.Delete -> write { downloads.delete(action.chapterIds) }
        }
    }

    private fun write(block: suspend () -> Unit) {
        state.value = UpdatesSelectionUiState(writing = true)

        viewModelScope.launch {
            try {
                withContext(NonCancellable) { block() }
            } finally {
                state.value = UpdatesSelectionUiState()
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                val interactors = container.interactors

                UpdatesSelectionViewModel(interactors.getChapter, interactors.setReadStatus, interactors.updateChapter,
                    container.downloads.listing)
            }
        }
    }
}
