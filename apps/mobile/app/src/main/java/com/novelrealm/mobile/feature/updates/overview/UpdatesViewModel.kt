// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/updates/UpdatesViewModel.kt.
// Modified for Novel Realm: manga renamed novel; one onAction for the screen's calls; the marks, bookmarks and
// downloads of a selection in UpdatesSelectionViewModel; the selection an immutable SelectionSet; no
// excluded-scanlator filter; the state of a queued chapter read again with the list rather than kept apart, a chapter
// being one text; the library update started by the shell, which says so.
package com.novelrealm.mobile.feature.updates.overview

import androidx.lifecycle.ViewModel
import com.novelrealm.mobile.core.data.libraryupdate.work.StartLibraryUpdate
import com.novelrealm.mobile.core.ui.noticequeue.LibraryRefresh
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.download.listing.ChapterDownloads
import com.novelrealm.mobile.core.data.download.listing.DownloadKey
import com.novelrealm.mobile.core.data.download.listing.onTap
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.updates.GetUpdates
import com.novelrealm.mobile.core.data.updates.UpdatesFilter
import com.novelrealm.mobile.core.data.updates.UpdatesFilters
import com.novelrealm.mobile.core.database.driver.SubscriberGate
import com.novelrealm.mobile.core.database.trace.TraceSection
import com.novelrealm.mobile.core.database.trace.tracedUntilFirst
import com.novelrealm.mobile.core.preference.checkbox.TriStateFilter
import com.novelrealm.mobile.core.data.libraryupdate.run.ManualUpdateStore
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.ui.selection.SelectionSet
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.updates.rows.UpdatesItem
import com.novelrealm.mobile.feature.updates.rows.toUpdatesUiModels
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus

private const val WINDOW_MONTHS = 3L

/**
 * Updates: the chapters found for the library's novels in the last three months, from the phone's database alone,
 * each with its state in the downloads. The rows are built on the computation dispatcher of [GetUpdates], off the main
 * thread.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UpdatesViewModel(
    getUpdates: GetUpdates,
    filters: UpdatesFilters,
    private val libraryPreferences: LibraryPreferences,
    private val downloads: ChapterDownloads,
    manual: ManualUpdateStore,
    startUpdate: StartLibraryUpdate,
) : ViewModel() {
    private val refresh = LibraryRefresh(viewModelScope, startUpdate::await)

    private val computation = getUpdates.computation

    private val subscriberGate = SubscriberGate()

    private val selection = MutableStateFlow(SelectionSet<Long>())

    private val filterOpen = MutableStateFlow(false)

    // Mihon's filter of the downloaded chapters runs on the rows, as their states come from the downloads, not the
    // database.
    private val updates = combine(
        filters.rows.flatMapLatest { getUpdates.subscribe(windowStart(), it).distinctUntilChanged() },
        downloads.changes,
        filters.downloaded,
    ) { updates, _, downloaded ->
        val states = downloads.statesOf(updates.map { DownloadKey(it.chapterId, it.sourceId, it.chapterUrl) })

        updates.map { UpdatesItem(it, downloadState = states[it.chapterId]) }
            .filter { downloaded.accepts(it.downloadState == Download.State.DOWNLOADED) }
    }
        .flowOn(computation)
        .tracedUntilFirst(TraceSection.UpdatesFirst)
        .stateIn(viewModelScope + subscriberGate, SharingStarted.Eagerly, null)

    val uiState: StateFlow<UpdatesUiState> = combine(
        updates,
        selection,
        filterOpen,
        combine(filters.rows, filters.downloaded) { chosen, downloaded ->
            chosen.isActive() || downloaded != TriStateFilter.DISABLED
        },
        libraryPreferences.lastUpdatedTimestamp.changes(),
    ) { updates, selection, filterOpen, hasActiveFilters, lastUpdated ->
        val items = updates.orEmpty().map { it.copy(selected = it.update.chapterId in selection.ids) }

        UpdatesUiState(isLoading = updates == null, hasActiveFilters = hasActiveFilters, items = items,
            uiModels = items.toUpdatesUiModels(ZoneId.systemDefault()), lastUpdated = lastUpdated,
            filterOpen = filterOpen)
    }.combine(manual.report) { state, report -> state.copy(manualReport = report) }
        .combine(refresh.state) { state, feedback -> state.copy(refresh = feedback) }
        .flowOn(computation)
        .stateIn(viewModelScope + subscriberGate, subscriberGate.whileSubscribed(5.seconds), UpdatesUiState())

    fun onAction(action: UpdatesAction) {
        when (action) {
            is UpdatesAction.Refresh -> refresh.start(null, action.fromPull)
            is UpdatesAction.RefreshShown -> refresh.dismiss(action.id)
            is UpdatesAction.Select -> selection.update {
                it.toggle(order(), action.chapterId, action.selected, action.fromLongPress)
            }
            is UpdatesAction.SelectAll -> selection.update {
                if (action.selected) it.all(order()) else SelectionSet<Long>()
            }
            UpdatesAction.InvertSelection -> selection.update { it.invert(order()) }
            UpdatesAction.ShowFilter -> filterOpen.value = true
            UpdatesAction.DismissFilter -> filterOpen.value = false
            UpdatesAction.Seen -> libraryPreferences.newUpdatesCount.set(0)
            is UpdatesAction.Download -> viewModelScope.launch {
                val state = uiState.value.items.find { it.update.chapterId == action.chapterId }?.downloadState

                downloads.onTap(action.tap, action.chapterId, state)
            }
            is UpdatesAction.OpenChapter, is UpdatesAction.OpenNovel -> Unit
        }
    }

    // The chapters in the order the list shows them; the selection itself is read from its own flow, not from the
    // rows, which lag behind it
    private fun order(): List<Long> = uiState.value.items.map { it.update.chapterId }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                UpdatesViewModel(container.interactors.getUpdates, container.updatesFilters,
                    container.libraryPreferences, container.downloads.listing, container.libraryUpdates.manual,
                    container.libraryUpdates.startLibraryUpdate)
            }
        }
    }
}

private fun UpdatesFilter.isActive(): Boolean =
    read != null || started != null || bookmarked != null || categories.isActive

/** Mihon's applyFilter: whether a row whose state is [state] passes this filter. */
private fun TriStateFilter.accepts(state: Boolean): Boolean = toBooleanOrNull()?.let { it == state } ?: true

/** Mihon's window of the updates: three months back from now, in the phone's calendar. */
private fun windowStart(): Instant =
    Instant.fromEpochMilliseconds(ZonedDateTime.now().minusMonths(WINDOW_MONTHS).toInstant().toEpochMilli())
