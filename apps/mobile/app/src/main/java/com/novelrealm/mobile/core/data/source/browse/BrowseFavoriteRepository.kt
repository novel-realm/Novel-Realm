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
// BrowseSourceViewModel.kt (changeMangaFavorite, addFavorite, getDuplicateLibraryManga, moveMangaToCategories) and the
// long press of BrowseSourceScreen.kt.
// Modified for Novel Realm: the source of a duplicate is named from the local catalog, a missing source included.
package com.novelrealm.mobile.core.data.source.browse

import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.category.GetCategories
import com.novelrealm.mobile.core.data.cover.CoverCache
import com.novelrealm.mobile.core.data.cover.removeCovers
import com.novelrealm.mobile.core.data.library.favorite.ToggleFavorite
import com.novelrealm.mobile.core.data.novel.DuplicateNovel
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novelchange.SetNovelDefaultChapterFlags
import com.novelrealm.mobile.core.data.novellookup.GetNovel
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.data.sourcedb.StoredSource
import com.novelrealm.mobile.core.preference.checkbox.CheckboxChoice
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** What the long press of a cover changes: Mihon's interactors of the library, and the files of the covers. */
class FavoriteRows(
    val toggleFavorite: ToggleFavorite,
    val getCategories: GetCategories,
    val setNovelDefaultChapterFlags: SetNovelDefaultChapterFlags,
    val sourceRepository: SourceRepository,
    val coverCache: CoverCache,
    val getNovel: GetNovel,
)

/** What a long press led to: each change is one local write, a question is left to the screen. */
sealed interface FavoriteOutcome {

    data object Added : FavoriteOutcome

    data object Removed : FavoriteOutcome

    data class Duplicates(val novel: Novel, val duplicates: List<DuplicateNovel>) : FavoriteOutcome

    data class AskCategories(val novel: Novel, val selection: List<CheckboxChoice<Category>>) : FavoriteOutcome
}

/** Mihon's long press of a cover in a browse: the novel joins the library, or leaves it. */
class BrowseFavoriteRepository(private val rows: FavoriteRows, private val ioDispatcher: CoroutineDispatcher) {

    /** The book may have joined or left the library while the dialog was open. */
    suspend fun current(novelId: Long): Novel? = rows.getNovel.await(novelId)

    /** Takes [novel] out of the library, or adds it unless a duplicate or the choice of its categories is to ask. */
    suspend fun toggle(novel: Novel): FavoriteOutcome = outcome(novel, rows.toggleFavorite.await(novel))

    /** Adds [novel] though the library holds a novel of the same title, unless its categories are to be chosen. */
    suspend fun addDuplicate(novel: Novel): FavoriteOutcome =
        outcome(novel, rows.toggleFavorite.await(novel, checkDuplicate = false))

    /** Adds [novel] to the library in the categories of [categoryIds], the default category when there are none. */
    suspend fun addTo(novel: Novel, categoryIds: List<Long>) {
        val categories = rows.getCategories.await().filter { it.id in categoryIds }

        rows.toggleFavorite.add(novel, categories)
        rows.setNovelDefaultChapterFlags.await(novel)
    }

    /** The source [novel] is read from, null when the phone never stored it. */
    suspend fun sourceOf(novel: Novel): StoredSource? = rows.sourceRepository.getSource(novel.source)

    private suspend fun outcome(novel: Novel, result: ToggleFavorite.Result): FavoriteOutcome = when (result) {
        ToggleFavorite.Result.Added -> {
            rows.setNovelDefaultChapterFlags.await(novel)
            FavoriteOutcome.Added
        }
        ToggleFavorite.Result.Removed -> {
            withContext(ioDispatcher) { novel.removeCovers(rows.coverCache) }
            FavoriteOutcome.Removed
        }
        is ToggleFavorite.Result.Duplicates -> FavoriteOutcome.Duplicates(novel, result.duplicates)
        is ToggleFavorite.Result.AskCategories -> FavoriteOutcome.AskCategories(novel, result.selection)
    }
}
