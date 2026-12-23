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
// (LibraryData, Library and DisplayPreferences).
// Modified for Novel Realm: no tracks; the random seed of the order kept with the data, so that a new shuffle draws
// again; the display mode and the columns read with the other display preferences.
package com.novelrealm.mobile.feature.library.pipeline

import androidx.compose.runtime.Immutable
import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.preference.library.LibraryDisplayMode
import com.novelrealm.mobile.core.preference.library.LibraryPreferences

/** The novels the filters and the search keep, before they are grouped by category. */
@Immutable
data class LibraryData(
    val isInitialized: Boolean = false,
    val showSystemCategory: Boolean = false,
    val categories: List<Category> = emptyList(),
    val favorites: List<LibraryItem> = emptyList(),
    val randomSeed: Int = 0,
) {
    val favoritesById: Map<Long, LibraryItem> by lazy { favorites.associateBy { it.id } }
}

/** The library as its pages show it: the ids of the novels of each category shown, in the category's order. */
@Immutable
data class Library(val data: LibraryData, val groupedFavorites: Map<Category, List<Long>>)

/** How the library draws its pages, from its preferences. */
@Immutable
data class LibraryDisplay(
    val displayMode: LibraryDisplayMode = LibraryDisplayMode.default,
    val portraitColumns: Int = LibraryPreferences.DEFAULT_PORTRAIT_COLUMNS,
    val landscapeColumns: Int = 0,
    val showCategoryTabs: Boolean = true,
    val showNovelCount: Boolean = false,
    val showContinueButton: Boolean = false,
)
