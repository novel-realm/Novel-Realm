// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/library/LibraryViewModel.kt.
// Modified for Novel Realm: manga renamed novel; split as the plan's porting rules say, the pipeline in
// LibraryPipeline, the selection in LibrarySelection and the changes of a selection in LibraryBatchEdits; one entry
// for the screen's actions.
package com.novelrealm.mobile.feature.library.overview

import androidx.lifecycle.ViewModel
import com.novelrealm.mobile.core.data.libraryupdate.work.StartLibraryUpdate
import com.novelrealm.mobile.core.ui.noticequeue.LibraryRefresh
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.library.shelf.LibraryShelfRepository
import com.novelrealm.mobile.core.database.driver.SubscriberGate
import com.novelrealm.mobile.core.database.trace.TraceSection
import com.novelrealm.mobile.core.database.trace.tracedUntilFirst
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.settings.BasePreferences
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.library.notice.LibraryNotices
import com.novelrealm.mobile.feature.library.pipeline.LibraryData
import com.novelrealm.mobile.feature.library.pipeline.LibraryPipeline
import com.novelrealm.mobile.feature.library.selection.LibraryBatchEdits
import com.novelrealm.mobile.feature.library.selection.LibrarySelection
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus

/**
 * The library tab: `libraryView` observed once, kept while the tab lives as Mihon's is, and held back while no screen
 * shows it, so that reading a chapter never queries the library again until the tab shows.
 */
class LibraryViewModel(
    shelfRepository: LibraryShelfRepository,
    private val libraryPreferences: LibraryPreferences,
    basePreferences: BasePreferences,
    startUpdate: StartLibraryUpdate,
) : ViewModel() {
    private val refresh = LibraryRefresh(viewModelScope, startUpdate::await)

    private val subscriberGate = SubscriberGate()

    private val pipeline = LibraryPipeline(shelfRepository, libraryPreferences, basePreferences)

    private val batch = LibraryBatchEdits(shelfRepository)

    private val searchQuery = MutableStateFlow<String?>(null)

    private val selection = MutableStateFlow(LibrarySelection())

    private val dialog = MutableStateFlow<LibraryDialog?>(null)

    private val activeCategoryIndex = MutableStateFlow(libraryPreferences.lastUsedCategory.get())

    private val notices = LibraryNotices(viewModelScope, shelfRepository)

    private val library = pipeline.library(searchQuery)
        .tracedUntilFirst(TraceSection.LibraryFirst)
        .stateIn(viewModelScope + subscriberGate, SharingStarted.Eagerly, null)

    val uiState: StateFlow<LibraryUiState> = combine(
        combine(library, basePreferences.downloadedOnly.changes(), ::Pair),
        combine(searchQuery, selection, dialog, ::Triple),
        combine(activeCategoryIndex, pipeline.display(), pipeline.hasActiveFilters(), ::Triple),
        notices.outcome,
        refresh.state,
    ) { (library, downloadedOnly), (searchQuery, selection, dialog), (activeCategoryIndex, display, hasActiveFilters),
        outcome, feedback ->
        LibraryUiState(
            isLoading = library == null,
            searchQuery = searchQuery,
            selection = selection.ids,
            hasActiveFilters = hasActiveFilters,
            downloadedOnly = downloadedOnly,
            display = display,
            dialog = dialog,
            libraryData = library?.data ?: LibraryData(),
            activeCategoryIndex = activeCategoryIndex,
            groupedFavorites = library?.groupedFavorites.orEmpty(),
            notices = outcome.notices,
            refresh = feedback,
            chapterToOpen = outcome.chapterToOpen,
        )
    }.stateIn(viewModelScope + subscriberGate, subscriberGate.whileSubscribed(5.seconds), LibraryUiState())

    fun onAction(action: LibraryAction) {
        when (action) {
            is LibraryAction.Refresh -> refresh.start(action.categoryId, action.fromPull)
            is LibraryAction.RefreshShown -> refresh.dismiss(action.id)
            is LibraryAction.Search -> searchQuery.value = action.query
            is LibraryAction.ChangePage -> updateActiveCategoryIndex(action.index)
            is LibraryAction.Selecting -> onSelection(action)
            LibraryAction.ShowSettings -> dialog.value = LibraryDialog.SettingsSheet
            LibraryAction.CloseDialog -> dialog.value = null
            is LibraryAction.Batch -> onBatch(action)
            is LibraryAction.NoticeEnded -> notices.end(action.id)
            is LibraryAction.ContinueReading -> uiState.value.libraryData.favoritesById[action.novelId]
                ?.let { notices.continueReading(it.libraryNovel.novel) }
            LibraryAction.ChapterOpened -> notices.chapterOpened()
            LibraryAction.NothingToPick -> notices.nothingToPick()
        }
    }

    private fun onSelection(action: LibraryAction.Selecting) {
        when (action) {
            is LibraryAction.ToggleSelection -> selection.update { it.toggle(action.categoryId, action.novelId) }
            is LibraryAction.ToggleRangeSelection -> {
                val items = uiState.value.getItemsForCategoryId(action.categoryId).map { it.id }

                selection.update { it.toggleRange(action.categoryId, action.novelId, items) }
            }
            LibraryAction.SelectAll -> selection.update { it.selectAll(activeItemIds()) }
            LibraryAction.InvertSelection -> selection.update { it.invert(activeItemIds()) }
            LibraryAction.ClearSelection -> clearSelection()
        }
    }

    private fun updateActiveCategoryIndex(index: Int) {
        activeCategoryIndex.value = index

        // Coerced here rather than read back from the state, which is derived asynchronously
        val lastIndex = uiState.value.displayedCategories.lastIndex.coerceAtLeast(0)
        libraryPreferences.lastUsedCategory.set(index.coerceIn(0, lastIndex))
    }

    private fun activeItemIds(): List<Long> {
        val state = uiState.value

        return state.getItemsForCategoryId(state.activeCategory?.id).map { it.id }
    }

    private fun clearSelection() {
        selection.value = LibrarySelection()
    }

    /** The novels selected, read from [selection] rather than the state, which may still hold the previous one. */
    private fun selectedItems() = selection.value.ids.mapNotNull { uiState.value.libraryData.favoritesById[it] }

    private fun openChangeCategoryDialog() {
        val items = selectedItems()
        val choices = batch.categoryChoices(items, uiState.value.displayedCategories)

        dialog.value = LibraryDialog.ChangeCategory(items.map { it.id }, choices)
    }

    private fun setCategories(action: LibraryAction.SetCategories) {
        val items = action.novelIds.mapNotNull { uiState.value.libraryData.favoritesById[it] }

        dialog.value = null
        clearSelection()
        viewModelScope.launch { batch.setCategories(items, action.include, action.exclude) }
    }

    private fun onBatch(action: LibraryAction.Batch) {
        when (action) {
            LibraryAction.OpenChangeCategory -> openChangeCategoryDialog()
            is LibraryAction.SetCategories -> setCategories(action)
            is LibraryAction.MarkRead -> {
                val ids = selection.value.ids

                clearSelection()
                viewModelScope.launch { batch.markRead(ids, action.read) }
            }
            is LibraryAction.DownloadSelection -> {
                val items = selectedItems()

                clearSelection()
                viewModelScope.launch { batch.download(items, action.amount) }
            }
            LibraryAction.RemoveSelection -> {
                val items = selectedItems()

                dialog.value = LibraryDialog.Remove(items, batch.hasDownloads(items))
            }
            is LibraryAction.ConfirmRemoval -> removeSelection(action)
        }
    }

    private fun removeSelection(action: LibraryAction.ConfirmRemoval) {
        val prompt = dialog.value as? LibraryDialog.Remove ?: return
        val deleteDownloads = prompt.hasDownloads && action.deleteDownloads

        if (!action.removeFromLibrary && !deleteDownloads) return

        dialog.value = null
        clearSelection()
        viewModelScope.launch {
            if (action.removeFromLibrary) batch.remove(prompt.items)

            if (deleteDownloads) batch.deleteDownloads(prompt.items)
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                LibraryViewModel(container.library.shelfRepository, container.libraryPreferences,
                    container.basePreferences, container.libraryUpdates.startLibraryUpdate)
            }
        }
    }
}
