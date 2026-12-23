// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/browse/migration/manga/
// MigrateMangaViewModel.kt.
// Modified for Novel Realm: manga renamed novel; the source is named by the key of its site, its novels are the
// favorites of the phone's database under it; a selection of several novels as the screen offers it.
package com.novelrealm.mobile.feature.explore.migratenovels

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.library.favorite.GetFavorites
import com.novelrealm.mobile.core.data.novel.asNovelCover
import com.novelrealm.mobile.core.data.novel.fetchable
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** Mihon's novels of a source to migrate: the library's novels of the source, by title, and those selected. */
@OptIn(ExperimentalCoroutinesApi::class)
class MigrateNovelsViewModel(
    getFavorites: GetFavorites,
    sourceRepository: SourceRepository,
    saved: SavedStateHandle,
) : ViewModel() {
    private val siteKey = saved.toRoute<MigrateNovelsRoute>().siteKey
    private val selection = MutableStateFlow<Set<Long>>(emptySet())
    private val source = flow { emit(sourceRepository.getSourceByKey(siteKey)) }

    val uiState: StateFlow<MigrateNovelsUiState> = combine(source, source.flatMapLatest { stored ->
        stored?.let { getFavorites.subscribe(it.id) } ?: flowOf(emptyList())
    }, selection) { stored, favorites, selected ->
        val novels = favorites.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            .map { MigratableNovel(it.id, it.title, it.asNovelCover().fetchable()) }

        MigrateNovelsUiState(isLoading = false, sourceName = stored?.name ?: siteKey, novels = novels,
            selection = selected.filterTo(HashSet()) { id -> novels.any { it.id == id } })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, MigrateNovelsUiState(sourceName = siteKey))

    fun onAction(action: MigrateNovelsAction) {
        when (action) {
            is MigrateNovelsAction.ToggleSelection -> selection.update { current ->
                if (action.novelId in current) current - action.novelId else current + action.novelId
            }
            MigrateNovelsAction.ClearSelection -> selection.value = emptySet()
            // The list follows the database: nothing to read again
            MigrateNovelsAction.Reload -> Unit
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                MigrateNovelsViewModel(container.interactors.getFavorites, container.database.sourceRepository,
                    createSavedStateHandle())
            }
        }
    }
}
