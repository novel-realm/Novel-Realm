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
// BrowseSourceScreen.kt (the dialogs of the long press).
// Modified for Novel Realm to share the confirmation with the library and the novel page.
package com.novelrealm.mobile.core.ui.favorite

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.core.ui.category.ChangeCategoryActions
import com.novelrealm.mobile.core.ui.category.ChangeCategoryDialog
import com.novelrealm.mobile.core.ui.category.DuplicateNovelActions
import com.novelrealm.mobile.core.ui.category.DuplicateNovelDialog
import com.novelrealm.mobile.core.ui.category.RemoveNovelActions
import com.novelrealm.mobile.core.ui.category.RemoveNovelDialog
import com.novelrealm.mobile.core.ui.category.RemoveNovelPrompt

@Composable
fun FavoriteDialog(question: FavoriteQuestion?, events: FavoriteEvents, modifier: Modifier = Modifier) {
    when (question) {
        null -> Unit
        is FavoriteQuestion.Remove -> RemoveNovelDialog(RemoveNovelPrompt(),
            RemoveNovelActions(events.onDismiss) { _, _ -> events.onRemove() }, modifier)
        is FavoriteQuestion.Duplicates -> DuplicateNovelDialog(question.duplicates, DuplicateNovelActions(
            onDismissRequest = events.onDismiss,
            onConfirm = { events.onAddDuplicate(question) },
            onOpenNovel = events.onOpenNovel,
            onMigrate = { events.onMigrate(it, question.novelId) },
        ), modifier)
        is FavoriteQuestion.Categories -> ChangeCategoryDialog(question.selection, ChangeCategoryActions(
            onDismissRequest = events.onDismiss,
            onEditCategories = events.onEditCategories,
            onConfirm = { include, _ -> events.onChoose(question, include) },
        ), modifier)
    }
}
