// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/mihon/feature/migration/list/MigrationListViewModel.kt.
// Modified for Novel Realm: manga renamed novel; the novels are rows of the phone's database, searched through the
// CandidateRepository and moved by MigrateNovelUseCase; no trackers; the progress as a dialog of the state.
package com.novelrealm.mobile.feature.explore.migrationlist

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.migration.migrate.MigrationNovels
import com.novelrealm.mobile.core.data.migration.search.Candidate
import com.novelrealm.mobile.core.data.migration.search.CandidateRepository
import com.novelrealm.mobile.core.data.migration.search.CandidateSearch
import com.novelrealm.mobile.core.data.migration.search.MigratedNovel
import com.novelrealm.mobile.core.data.migration.search.MigrationPickStore
import com.novelrealm.mobile.core.data.migration.settings.MigrationSearchSettings
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.asNovelCover
import com.novelrealm.mobile.core.data.novel.fetchable
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.sitenetwork.checks.Unattended
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.explore.migratedialog.move
import com.novelrealm.mobile.feature.explore.migrationconfig.searchSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** As Mihon: five target sources are searched at once when the match is the one furthest ahead. */
private const val PARALLEL_SOURCES = 5

/**
 * Mihon's migration list: each novel is searched in turn on the target sources, in their order, and the member then
 * migrates or copies them all, or one at a time, or searches one by hand.
 */
class MigrationListViewModel(
    private val candidateRepository: CandidateRepository,
    private val migrationNovels: MigrationNovels,
    private val preferences: SourcePreferences,
    private val migrationPickStore: MigrationPickStore,
    saved: SavedStateHandle,
) : ViewModel() {
    private val route = saved.toRoute<MigrationListRoute>()
    private val state = MutableStateFlow(MigrationListUiState())
    val uiState: StateFlow<MigrationListUiState> = state.asStateFlow()
    private val searches = mutableMapOf<Long, Job>()
    private val picked = mutableSetOf<Long>()
    private var migrateJob: Job? = null

    init {
        viewModelScope.launch { start() }
        viewModelScope.launch {
            migrationPickStore.pick.filterNotNull().collect { pick ->
                migrationPickStore.take(pick)
                usePick(pick.novelId) { pick.target }
            }
        }
    }

    fun onAction(action: MigrationListAction) {
        when (action) {
            is MigrationListAction.PickFromSource -> usePick(action.novelId) { migrationNovels.novel(action.targetId) }
            is MigrationListAction.Skip -> {
                searches.remove(action.novelId)?.cancel()
                remove(action.novelId)
            }
            is MigrationListAction.MigrateNow -> viewModelScope.launch { migrateNow(action.novelId, action.copy) }
            is MigrationListAction.ShowMigrateDialog -> state.update { current ->
                current.copy(dialog = MigrationListDialog.Migrate(action.copy, current.items.size,
                    current.items.count { it.result == MatchResult.NotFound }))
            }
            is MigrationListAction.MigrateAll -> migrateAll(copy = action.copy)
            MigrationListAction.CancelMigrate -> migrateJob?.cancel()
            MigrationListAction.ShowExitDialog -> state.update { it.copy(dialog = MigrationListDialog.Exit) }
            MigrationListAction.DismissDialog -> state.update { it.copy(dialog = null) }
            MigrationListAction.Retry -> {
                state.update { it.copy(isLoading = true, error = null) }
                viewModelScope.launch { start() }
            }
        }
    }

    private suspend fun start() {
        val items = coroutineScope { route.ids().map { async { migrating(it) } }.awaitAll() }.filterNotNull()

        state.update { it.copy(isLoading = false, items = items, finished = items.isEmpty()) }
        runMigrations()
    }

    private suspend fun migrating(novelId: Long): MigratingNovel? = migrationNovels.row(novelId)?.let { row ->
        MigratingNovel(row.migrated, row.novel.asNovelCover().fetchable(), row.sourceName, row.chapterCount,
            row.latestNumber?.toFloat())
    }

    private suspend fun runMigrations() {
        val settings = preferences.searchSettings()
        val sources = candidateRepository.chosenSources().map { it.id }
        val mode = CandidateSearch(settings.deepSearch, route.extraQuery.trim().ifEmpty { null })

        for (id in state.value.items.map { it.id }) {
            val item = state.value.items.firstOrNull { it.id == id }
                ?.takeIf { it.result == MatchResult.Searching && id !in picked } ?: continue
            val search = viewModelScope.launch(Unattended) {
                found(item, candidateRepository.match(item.novel, sources, settings, mode), settings)
            }

            searches[id] = search
            search.join()
        }
    }

    /** Shows what the search of [item] found, and hides it as the options of the sheet ask. */
    private fun found(item: MigratingNovel, candidate: Candidate?, settings: MigrationSearchSettings) {
        setResult(item.id, candidate?.let(MatchResult::Found) ?: MatchResult.NotFound)

        val latest = item.latestNumber?.toDouble() ?: 0.0
        val hidden = if (candidate == null) settings.hideUnmatched
            else settings.hideWithoutUpdates && (candidate.latestNumber ?: 0.0) <= latest

        if (hidden) remove(item.id)
    }

    /** Mihon's match override: the novel picked by hand in the manual search becomes the match. */
    private fun usePick(novelId: Long, target: suspend () -> Novel?) {
        if (state.value.items.none { it.id == novelId }) return

        picked += novelId
        searches.remove(novelId)?.cancel()
        setResult(novelId, MatchResult.Searching)
        searches[novelId] = viewModelScope.launch {
            val candidate = target()?.let { candidateRepository.candidate(it) }?.takeIf { it.chapterCount > 0 }

            if (candidate == null) {
                setResult(novelId, MatchResult.NotFound, UiText.Resource(R.string.migration_no_chapters_message))
            } else {
                setResult(novelId, MatchResult.Found(candidate))
            }
        }
    }

    private suspend fun migrateNow(novelId: Long, copy: Boolean) {
        val item = state.value.items.firstOrNull { it.id == novelId } ?: return
        val match = item.result as? MatchResult.Found ?: return

        move(item, match.candidate, copy)
    }

    private fun migrateAll(copy: Boolean) {
        val job = viewModelScope.launch(Unattended) {
            val items = state.value.items
            var failures = 0

            state.update { it.copy(dialog = MigrationListDialog.Progress(0f)) }
            items.forEachIndexed { index, item ->
                val match = item.result as? MatchResult.Found

                if (match != null && !move(item, match.candidate, copy)) failures++

                state.update { it.copy(dialog = MigrationListDialog.Progress((index + 1f) / items.size)) }
            }

            state.update { it.copy(finished = failures == 0) }
        }

        job.invokeOnCompletion { _ -> state.update { it.copy(dialog = null) } }
        migrateJob = job
    }

    /** Moves [item] to [candidate]; on success the novel leaves the list, otherwise it shows why. */
    private suspend fun move(item: MigratingNovel, candidate: Candidate, copy: Boolean): Boolean {
        val current = migrationNovels.novel(item.id) ?: return false
        val error = migrationNovels.migrateNovel.move(current, candidate.novel, copy)

        if (error == null) remove(item.id) else setResult(item.id, item.result, error)

        return error == null
    }

    private fun setResult(novelId: Long, result: MatchResult, error: UiText? = null) = state.update { current ->
        current.copy(items = current.items.map { item ->
            if (item.id == novelId) item.copy(result = result, error = error) else item
        })
    }

    /** Takes the novel out of the list; Mihon leaves the list once it is empty. */
    private fun remove(novelId: Long) = state.update { current ->
        val items = current.items.filterNot { it.id == novelId }

        current.copy(items = items, finished = current.finished || items.isEmpty())
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                MigrationListViewModel(container.candidateRepository, container.migrations,
                    container.sourcePreferences, container.migrationPickStore, createSavedStateHandle())
            }
        }
    }
}

/**
 * Mihon's match of [novel] on the target [sources]: the first source in their order to find it, or, to prioritize by
 * chapters, the match furthest ahead among all of them, searched five at a time.
 */
private suspend fun CandidateRepository.match(novel: MigratedNovel, sources: List<Long>,
    settings: MigrationSearchSettings, mode: CandidateSearch): Candidate? {
    val titles = titlesOf(novel)

    if (!settings.prioritizeByChapters) return sources.firstNotNullOfOrNull { search(novel, titles, it, mode) }

    val permits = Semaphore(PARALLEL_SOURCES)
    val candidates = coroutineScope {
        sources.map { source -> async { permits.withPermit { search(novel, titles, source, mode) } } }.awaitAll()
    }

    return candidates.filterNotNull().filter { it.chapterCount > 0 }.maxByOrNull { it.latestNumber ?: 0.0 }
}
