// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/library/LibraryViewModel.kt
// (State and Dialog).
// Modified for Novel Realm: manga renamed novel; the display preferences in one value; the notices of the screen and
// the chapter a resume button found kept in the state, which the screen shows then acknowledges; the title of the bar
// left for the screen to word.
package com.novelrealm.mobile.feature.library.overview

import androidx.compose.runtime.Immutable
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.ui.noticequeue.RefreshFeedback
import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.preference.checkbox.CheckboxChoice
import com.novelrealm.mobile.feature.library.notice.LibraryNotice
import com.novelrealm.mobile.feature.library.pipeline.LibraryData
import com.novelrealm.mobile.feature.library.pipeline.LibraryDisplay
import com.novelrealm.mobile.feature.library.pipeline.LibraryItem

@Immutable
data class LibraryUiState(
    val isLoading: Boolean = true,
    val refresh: RefreshFeedback = RefreshFeedback(),
    val searchQuery: String? = null,
    val selection: Set<Long> = emptySet(),
    val hasActiveFilters: Boolean = false,
    val downloadedOnly: Boolean = false,
    val display: LibraryDisplay = LibraryDisplay(),
    val dialog: LibraryDialog? = null,
    val libraryData: LibraryData = LibraryData(),
    val activeCategoryIndex: Int = 0,
    val groupedFavorites: Map<Category, List<Long>> = emptyMap(),
    val notices: List<LibraryNotice> = emptyList(),
    val chapterToOpen: Long? = null,
) {
    val displayedCategories: List<Category> = groupedFavorites.keys.toList()

    val coercedActiveCategoryIndex: Int =
        activeCategoryIndex.coerceIn(0, displayedCategories.lastIndex.coerceAtLeast(0))

    val activeCategory: Category? = displayedCategories.getOrNull(coercedActiveCategoryIndex)

    val isLibraryEmpty: Boolean = libraryData.favorites.isEmpty()

    val emptyMessage: Int? = when {
        !isLibraryEmpty || !searchQuery.isNullOrEmpty() || hasActiveFilters -> null
        downloadedOnly -> R.string.library_no_matches_empty
        else -> R.string.library_empty
    }

    val selectionMode: Boolean = selection.isNotEmpty()

    val selectedItems: List<LibraryItem> get() = selection.mapNotNull { libraryData.favoritesById[it] }

    /** Mihon's tabs show while asked for, and while a search runs, so that its matches in each category show. */
    val showPageTabs: Boolean = display.showCategoryTabs || !searchQuery.isNullOrEmpty()

    /** Mihon hides the row when its only tab would be the default category. */
    val showTabRow: Boolean = showPageTabs &&
        (displayedCategories.size > 1 || displayedCategories.firstOrNull()?.isSystemCategory == false)

    fun getItemsForCategoryId(categoryId: Long?): List<LibraryItem> {
        val category = displayedCategories.find { it.id == categoryId } ?: return emptyList()

        return getItemsForCategory(category)
    }

    fun getItemsForCategory(category: Category): List<LibraryItem> =
        groupedFavorites[category].orEmpty().mapNotNull { libraryData.favoritesById[it] }

    fun getItemCountForCategory(category: Category): Int? =
        if (display.showNovelCount || !searchQuery.isNullOrEmpty()) groupedFavorites[category]?.size else null

    /** The bar's title: the category shown when no tabs name it, and the count asked for. */
    fun toolbarTitle(page: Int): LibraryToolbarTitle {
        val category = displayedCategories.getOrNull(page) ?: return LibraryToolbarTitle()
        val count = when {
            !display.showNovelCount -> null
            !display.showCategoryTabs -> getItemCountForCategory(category)
            else -> libraryData.favorites.size
        }

        return LibraryToolbarTitle(category.takeUnless { display.showCategoryTabs }, count)
    }
}

/** The category the bar names, null for the library's own name, and the count of novels beside it. */
data class LibraryToolbarTitle(val category: Category? = null, val count: Int? = null)

sealed interface LibraryDialog {
    data object SettingsSheet : LibraryDialog

    data class Remove(val items: List<LibraryItem>, val hasDownloads: Boolean) : LibraryDialog

    data class ChangeCategory(val novelIds: List<Long>, val initialSelection: List<CheckboxChoice<Category>>) :
        LibraryDialog
}

