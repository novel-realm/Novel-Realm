// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/manga/MangaViewModel.kt
// (toggleFavorite).
// Modified for Novel Realm: out of the screen's model, so that the novel page, Explorer and the library share it; the
// default category kept by uuid and the question of a category apart from it; the dialogs the screen shows are
// results; a custom cover kept when the novel leaves, the sync holding it; the question of its downloads asked by
// the screen; a novel added asks for its server ids, wherever it is added from; the toggle is traced.
package com.novelrealm.mobile.core.data.library.favorite

import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.category.GetCategories
import com.novelrealm.mobile.core.data.category.SetNovelCategories
import com.novelrealm.mobile.core.data.cover.CoverCache
import com.novelrealm.mobile.core.data.cover.removeCovers
import com.novelrealm.mobile.core.data.novel.DuplicateNovel
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novelchange.UpdateNovel
import com.novelrealm.mobile.core.database.trace.TraceSection
import com.novelrealm.mobile.core.database.trace.traced
import com.novelrealm.mobile.core.preference.checkbox.CheckboxChoice
import com.novelrealm.mobile.core.preference.checkbox.mapAsCheckboxChoice
import com.novelrealm.mobile.core.preference.library.LibraryPreferences

/** What follows a change of the library: the covers of a novel that leaves, the server ids of one that joins. */
class LibraryFollowUps(val coverCache: CoverCache, val requestLink: suspend (novelId: Long) -> Unit)

class ToggleFavorite(
    private val updateNovel: UpdateNovel,
    private val getDuplicateLibraryNovel: GetDuplicateLibraryNovel,
    private val getCategories: GetCategories,
    private val setNovelCategories: SetNovelCategories,
    private val libraryPreferences: LibraryPreferences,
    private val followUps: LibraryFollowUps,
) {

    /**
     * Takes [novel] out of the library, the cover kept of it deleted, or adds it, unless a duplicate or the choice of
     * its categories is to ask.
     */
    suspend fun await(novel: Novel, checkDuplicate: Boolean = true): Result =
        traced(TraceSection.Favorite) { toggle(novel, checkDuplicate) }

    private suspend fun toggle(novel: Novel, checkDuplicate: Boolean): Result {
        if (novel.favorite) {
            updateNovel.awaitUpdateFavorite(novel.id, false)
            novel.removeCovers(followUps.coverCache)

            return Result.Removed
        }

        val duplicates = if (checkDuplicate) getDuplicateLibraryNovel(novel) else emptyList()

        return if (duplicates.isEmpty()) addOrAsk(novel) else Result.Duplicates(duplicates)
    }

    /** Whether adding [novel] asks first: a duplicate of the library to compare, or the categories to choose. */
    suspend fun asks(novel: Novel): Boolean {
        if (getDuplicateLibraryNovel(novel).isNotEmpty()) return true

        return libraryPreferences.askCategory.get() && getCategories.await().any { !it.isSystemCategory }
    }

    /** Adds [novel] to the library in [categories], the default category when there are none. */
    suspend fun add(novel: Novel, categories: List<Category>): Result {
        updateNovel.awaitUpdateFavorite(novel.id, true)
        setNovelCategories.await(novel.id, categories.map { it.id })
        followUps.requestLink(novel.id)

        return Result.Added
    }

    private suspend fun addOrAsk(novel: Novel): Result {
        val categories = getCategories.await().filterNot(Category::isSystemCategory)
        val defaultUuid = libraryPreferences.defaultCategory.get()
        val defaultCategory = categories.find { defaultUuid.isNotEmpty() && it.uuid == defaultUuid }

        if (categories.isNotEmpty() && libraryPreferences.askCategory.get()) {
            return Result.AskCategories(categories.mapAsCheckboxChoice { false })
        }

        return add(novel, listOfNotNull(defaultCategory))
    }

    sealed interface Result {
        data object Added : Result
        data object Removed : Result

        /** Novels of the library of the same title: the member decides whether to add this one too. */
        data class Duplicates(val duplicates: List<DuplicateNovel>) : Result

        /** The member chooses the categories of the novel, none chosen at first. */
        data class AskCategories(val selection: List<CheckboxChoice<Category>>) : Result
    }
}
