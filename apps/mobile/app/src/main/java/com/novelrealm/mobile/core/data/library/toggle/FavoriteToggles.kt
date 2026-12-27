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
package com.novelrealm.mobile.core.data.library.toggle

import com.novelrealm.mobile.core.data.library.favorite.toCard
import com.novelrealm.mobile.core.data.library.favorite.toOption
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.source.browse.BrowseFavoriteRepository
import com.novelrealm.mobile.core.data.source.browse.FavoriteOutcome
import com.novelrealm.mobile.core.ui.favorite.FavoritePrompt
import com.novelrealm.mobile.core.ui.favorite.FavoriteQuestion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class FavoriteToggles(
    private val repository: BrowseFavoriteRepository,
    private val scope: CoroutineScope,
    private val update: (FavoritePrompt) -> Unit,
) {

    private var pending: Job? = null

    fun hold(novel: Novel) {
        if (pending?.isActive == true) return

        if (novel.favorite) update(FavoritePrompt(FavoriteQuestion.Remove(novel.id)))
        else press { repository.toggle(novel) }
    }

    /** An add from a heading cannot remove a book already added on another screen. */
    fun add(resolve: suspend () -> Novel?) = press {
        resolve()?.takeUnless { it.favorite }?.let { repository.toggle(it) }
    }

    fun remove(question: FavoriteQuestion.Remove) = press {
        repository.current(question.novelId)?.takeIf { it.favorite }?.let { repository.toggle(it) }
    }

    fun addDuplicate(question: FavoriteQuestion.Duplicates) = press {
        repository.current(question.novelId)?.takeUnless { it.favorite }?.let { repository.addDuplicate(it) }
    }

    fun choose(question: FavoriteQuestion.Categories, categoryIds: List<Long>) = press {
        repository.current(question.novelId)?.takeUnless { it.favorite }?.let { repository.addTo(it, categoryIds) }
        null
    }

    fun dismiss() = update(FavoritePrompt())

    private fun press(toggle: suspend () -> FavoriteOutcome?) {
        if (pending?.isActive == true) return

        dismiss()
        pending = scope.launch {
            when (val outcome = toggle()) {
                FavoriteOutcome.Added, FavoriteOutcome.Removed, null -> Unit
                is FavoriteOutcome.Duplicates -> {
                    val cards = outcome.duplicates.map { it.toCard(repository.sourceOf(it.novel)) }

                    update(FavoritePrompt(FavoriteQuestion.Duplicates(outcome.novel.id, cards)))
                }
                is FavoriteOutcome.AskCategories -> {
                    val options = outcome.selection.map { it.toOption() }

                    update(FavoritePrompt(FavoriteQuestion.Categories(outcome.novel.id, options)))
                }
            }
        }
    }
}
