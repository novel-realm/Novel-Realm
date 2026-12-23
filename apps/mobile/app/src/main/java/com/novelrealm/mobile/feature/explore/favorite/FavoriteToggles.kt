// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/browse/source/browse/
// BrowseSourceViewModel.kt (Dialog, setDialog, addFavorite) and the long press of BrowseSourceScreen.kt.
// Modified for Novel Realm to hold the dialogs as values of the screen state.
package com.novelrealm.mobile.feature.explore.favorite

import androidx.compose.runtime.Immutable
import com.novelrealm.mobile.core.data.library.favorite.toCard
import com.novelrealm.mobile.core.data.library.favorite.toOption
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.source.browse.BrowseFavoriteRepository
import com.novelrealm.mobile.core.data.source.browse.FavoriteOutcome
import com.novelrealm.mobile.core.preference.checkbox.CheckboxChoice
import com.novelrealm.mobile.core.ui.category.CategoryOption
import com.novelrealm.mobile.core.ui.category.DuplicateNovelCard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What the long press of a cover asks the member, Mihon's dialogs of a browse. */
sealed interface FavoriteQuestion {

    val novel: Novel

    data class Remove(override val novel: Novel) : FavoriteQuestion

    /** Novels of the same title are in the library already. */
    data class Duplicates(override val novel: Novel, val duplicates: List<DuplicateNovelCard>) : FavoriteQuestion

    /** The categories [novel] joins the library in. */
    data class Categories(override val novel: Novel, val selection: List<CheckboxChoice<CategoryOption>>) :
        FavoriteQuestion
}

/** What the dialogs of a long press lead to, to what the screen does with them. */
@Immutable
data class FavoriteEvents(
    val onRemove: () -> Unit,
    val onAddDuplicate: (FavoriteQuestion.Duplicates) -> Unit,
    val onChoose: (FavoriteQuestion.Categories, categoryIds: List<Long>) -> Unit,
    val onDismiss: () -> Unit,
    val onOpenNovel: (novelId: Long) -> Unit,
    val onMigrate: (fromNovelId: Long, toNovelId: Long) -> Unit,
    val onEditCategories: () -> Unit,
)

@Immutable
data class FavoritePrompt(val question: FavoriteQuestion? = null)

class FavoriteToggles(
    private val repository: BrowseFavoriteRepository,
    private val scope: CoroutineScope,
    private val update: ((FavoritePrompt) -> FavoritePrompt) -> Unit,
) {

    fun hold(novel: Novel) {
        if (novel.favorite) update { FavoritePrompt(FavoriteQuestion.Remove(novel)) }
        else press { repository.toggle(novel) }
    }

    fun remove(question: FavoriteQuestion.Remove) = press { repository.toggle(question.novel) }

    fun addDuplicate(question: FavoriteQuestion.Duplicates) = press { repository.addDuplicate(question.novel) }

    fun choose(question: FavoriteQuestion.Categories, categoryIds: List<Long>) {
        update { it.copy(question = null) }
        scope.launch { repository.addTo(question.novel, categoryIds) }
    }

    fun dismiss() = update { it.copy(question = null) }

    private fun press(toggle: suspend () -> FavoriteOutcome) {
        update { it.copy(question = null) }

        scope.launch {
            when (val outcome = toggle()) {
                FavoriteOutcome.Added, FavoriteOutcome.Removed -> Unit
                is FavoriteOutcome.Duplicates -> {
                    val cards = outcome.duplicates.map { it.toCard(repository.sourceOf(it.novel)) }

                    update { it.copy(question = FavoriteQuestion.Duplicates(outcome.novel, cards)) }
                }
                is FavoriteOutcome.AskCategories -> {
                    val options = outcome.selection.map { it.toOption() }

                    update { it.copy(question = FavoriteQuestion.Categories(outcome.novel, options)) }
                }
            }
        }
    }
}
