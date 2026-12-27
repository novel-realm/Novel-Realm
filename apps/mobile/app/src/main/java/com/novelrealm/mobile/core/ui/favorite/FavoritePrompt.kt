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
package com.novelrealm.mobile.core.ui.favorite

import androidx.compose.runtime.Immutable
import com.novelrealm.mobile.core.preference.checkbox.CheckboxChoice
import com.novelrealm.mobile.core.ui.category.CategoryOption
import com.novelrealm.mobile.core.ui.category.DuplicateNovelCard

/** What the long press of a cover asks the member, Mihon's dialogs of a browse. */
sealed interface FavoriteQuestion {

    val novelId: Long

    data class Remove(override val novelId: Long) : FavoriteQuestion

    /** Novels of the same title are in the library already. */
    data class Duplicates(override val novelId: Long, val duplicates: List<DuplicateNovelCard>) : FavoriteQuestion

    /** The categories chosen for [novelId]. */
    data class Categories(override val novelId: Long, val selection: List<CheckboxChoice<CategoryOption>>) :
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
