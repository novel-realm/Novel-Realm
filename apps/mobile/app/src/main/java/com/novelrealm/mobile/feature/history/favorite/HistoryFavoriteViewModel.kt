// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, addFavorite, moveMangaToCategoriesAndAddToLibrary and the dialogs they open
// in app/src/main/java/eu/kanade/tachiyomi/ui/history/HistoryViewModel.kt.
// Modified for Novel Realm: manga renamed novel; a view model of its own, so that History's keeps three dependencies;
// the choice of the default category made by ToggleFavorite; no tracking.
package com.novelrealm.mobile.feature.history.favorite

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.library.favorite.ToggleFavorite
import com.novelrealm.mobile.core.data.library.favorite.toCard
import com.novelrealm.mobile.core.data.library.favorite.toOption
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novellookup.GetNovel
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Adds the novel [novelId] of History to the library, as Mihon's heart of History does. */
class HistoryFavoriteViewModel(
    private val novelId: Long,
    private val getNovel: GetNovel,
    private val toggleFavorite: ToggleFavorite,
    private val sourceRepository: SourceRepository,
) : ViewModel() {

    private val state = MutableStateFlow<HistoryFavoriteUiState>(HistoryFavoriteUiState.Working)

    val uiState: StateFlow<HistoryFavoriteUiState> = state.asStateFlow()

    private var categories: List<Category> = emptyList()

    fun onAction(action: HistoryFavoriteAction) {
        when (action) {
            HistoryFavoriteAction.Start -> run { novel ->
                if (novel.favorite) ToggleFavorite.Result.Added else toggleFavorite.await(novel)
            }
            HistoryFavoriteAction.AddAnyway -> run { toggleFavorite.await(it, checkDuplicate = false) }
            is HistoryFavoriteAction.ConfirmCategories -> run { novel ->
                toggleFavorite.add(novel, categories.filter { it.id in action.include })
            }
            HistoryFavoriteAction.Dismiss -> state.value = HistoryFavoriteUiState.Done
        }
    }

    private fun run(step: suspend (Novel) -> ToggleFavorite.Result) {
        state.value = HistoryFavoriteUiState.Working

        viewModelScope.launch {
            val novel = getNovel.await(novelId)

            state.value = if (novel == null) HistoryFavoriteUiState.Done else show(step(novel))
        }
    }

    private suspend fun show(result: ToggleFavorite.Result): HistoryFavoriteUiState = when (result) {
        ToggleFavorite.Result.Added, ToggleFavorite.Result.Removed -> HistoryFavoriteUiState.Done
        is ToggleFavorite.Result.Duplicates -> HistoryFavoriteUiState.Duplicates(result.duplicates.map { duplicate ->
            duplicate.toCard(sourceRepository.getSource(duplicate.novel.source))
        })
        is ToggleFavorite.Result.AskCategories -> {
            categories = result.selection.map { it.value }

            HistoryFavoriteUiState.AskCategories(result.selection.map { it.toOption() })
        }
    }

    companion object {
        fun factory(novelId: Long) = viewModelFactory {
            initializer {
                val container = appContainer()

                HistoryFavoriteViewModel(novelId, container.interactors.getNovel, container.interactors.toggleFavorite,
                    container.database.sourceRepository)
            }
        }
    }
}
