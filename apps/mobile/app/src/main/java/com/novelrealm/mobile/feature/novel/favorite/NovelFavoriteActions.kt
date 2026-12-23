// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, toggleFavorite, showChangeCategoryDialog and
// moveMangaToCategoriesAndAddToLibrary of app/src/main/java/eu/kanade/tachiyomi/ui/manga/MangaViewModel.kt.
// Modified for Novel Realm to draw the heart before its write when no questions remain.
package com.novelrealm.mobile.feature.novel.favorite

import com.novelrealm.mobile.core.data.library.favorite.ToggleFavorite
import com.novelrealm.mobile.core.data.library.favorite.toCard
import com.novelrealm.mobile.core.data.library.favorite.toOption
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novelpage.NovelEditRepository
import com.novelrealm.mobile.core.data.novelpage.NovelPageRepository
import com.novelrealm.mobile.core.preference.checkbox.CheckboxChoice
import com.novelrealm.mobile.core.ui.category.CategoryOption
import com.novelrealm.mobile.core.ui.category.DuplicateNovelCard
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The questions the heart asks and the state to draw until the database reflects a change. */
internal class FavoriteEvents(
    val onAskCategories: (List<CheckboxChoice<CategoryOption>>) -> Unit,
    val onDuplicates: (List<DuplicateNovelCard>) -> Unit,
    val onAskRemoval: (Novel) -> Unit,
    val onShown: (favorite: Boolean?) -> Unit = {},
)

/**
 * Mihon's heart and categories of a novel: one write of the novel's row in or out of the library, the categories
 * asked only when the library has some and no default is set. The heart is drawn before the write, once the
 * member has answered any questions.
 */
internal class NovelFavoriteActions(
    private val edits: NovelEditRepository,
    private val page: NovelPageRepository,
    private val scope: CoroutineScope,
    private val events: FavoriteEvents,
) {

    private var shown: Boolean? = null
    private var addingAsks: Boolean? = null
    private var asking: Job? = null

    /** The heart tapped on [row], as it shows: drawn at once when nothing is to ask, then written. */
    fun tap(row: Novel) {
        val showing = shown ?: row.favorite

        if (showing) return events.onAskRemoval(row)

        if (addingAsks == false) show(true)

        add(row.shownInLibrary(showing))
    }

    /** The novel's row as read: a heart it now agrees with is drawn from it, and adding it is known to ask or not. */
    fun follow(row: Novel) {
        if (shown == row.favorite) show(null)

        asking?.cancel()
        addingAsks = null
        asking = if (row.favorite) null else scope.launch { addingAsks = edits.addingAsks(row) }
    }

    fun remove(novel: Novel, onRemoved: () -> Unit) {
        show(false)
        scope.launch {
            if (edits.toggleFavorite(novel) == ToggleFavorite.Result.Removed) onRemoved() else show(null)
        }
    }

    fun add(novel: Novel, checkDuplicate: Boolean = true) {
        if (novel.favorite) return

        scope.launch {
            val result = edits.toggleFavorite(novel, checkDuplicate)

            if (result.favorite() == null) show(null)

            when (result) {
                ToggleFavorite.Result.Added, ToggleFavorite.Result.Removed -> Unit
                is ToggleFavorite.Result.Duplicates -> events.onDuplicates(result.duplicates.map { duplicate ->
                    duplicate.toCard(page.site(duplicate.novel).site.stored)
                })
                is ToggleFavorite.Result.AskCategories -> events.onAskCategories(result.selection.map { it.toOption() })
            }
        }
    }

    private fun show(favorite: Boolean?) {
        shown = favorite
        events.onShown(favorite)
    }

    /** Mihon's long press of the heart: the categories of a novel already in the library. */
    fun editCategories(novel: Novel) {
        scope.launch { events.onAskCategories(edits.categoryChoices(novel.id).map { it.toOption() }) }
    }

    /** The categories chosen: those of a novel in the library, or the novel added in them. */
    fun setCategories(novel: Novel, categoryIds: List<Long>) {
        scope.launch {
            if (novel.favorite) edits.setCategories(novel.id, categoryIds) else edits.addToLibrary(novel, categoryIds)
        }
    }
}

/** [this] as the heart shows it, in the library or out of it, before the row says so. */
internal fun Novel.shownInLibrary(favorite: Boolean): Novel = when {
    favorite == this.favorite -> this
    favorite -> copy(favoriteAt = Clock.System.now())
    else -> copy(favoriteAt = null)
}

private fun ToggleFavorite.Result.favorite(): Boolean? = when (this) {
    ToggleFavorite.Result.Added -> true
    ToggleFavorite.Result.Removed -> false
    else -> null
}
