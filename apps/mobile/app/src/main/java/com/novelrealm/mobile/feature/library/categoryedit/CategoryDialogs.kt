// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88,
// app/src/main/java/eu/kanade/presentation/category/components/CategoryDialogs.kt.
// Modified for Novel Realm: the name field shared by the dialog that creates and the one that renames, which also
// refuses a name longer than the sync carries.
package com.novelrealm.mobile.feature.library.categoryedit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmDialog
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmEvents
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmation
import com.novelrealm.mobile.core.designsystem.field.NrFieldModel

/** The longest name of a category, which the server keeps for the other devices of the member. */
internal const val MAX_CATEGORY_NAME_LENGTH = 100

/** Why [name] cannot name a category, null when it can; [names] are those the categories already have. */
internal fun categoryNameProblem(name: String, names: List<String>): CategoryNameProblem? = when {
    name.isEmpty() -> CategoryNameProblem.Required
    name in names -> CategoryNameProblem.Taken
    name.length > MAX_CATEGORY_NAME_LENGTH -> CategoryNameProblem.TooLong
    else -> null
}

internal enum class CategoryNameProblem { Required, Taken, TooLong }

@Composable
internal fun CategoryCreateDialog(onDismissRequest: () -> Unit, categories: List<String>,
    modifier: Modifier = Modifier, onCreate: (String) -> Unit) {
    val events = NameEvents(onDismissRequest, onCreate)

    CategoryNameDialog(null, categories, events, modifier)
}

@Composable
internal fun CategoryRenameDialog(onDismissRequest: () -> Unit, categories: List<String>, category: String,
    onRename: (String) -> Unit) {
    CategoryNameDialog(category, categories, NameEvents(onDismissRequest, onRename))
}

private data class NameEvents(val dismiss: () -> Unit, val save: (String) -> Unit)

@Composable
private fun CategoryNameDialog(category: String?, categories: List<String>, events: NameEvents,
    modifier: Modifier = Modifier) {
    var name by rememberSaveable(category, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(category.orEmpty()))
    }

    val creating = category == null
    val changed = category != name.text
    val problem = categoryNameProblem(name.text, categories)
    val field = NrFieldModel(name, stringResource(R.string.library_shelf_name_label),
        help = stringResource(R.string.common_required), error = nameError(problem.takeIf { changed }))
    val title = if (creating) R.string.library_shelf_add_title else R.string.library_shelf_rename_title
    val action = if (creating) R.string.library_shelf_add_label else R.string.library_shelf_rename_label

    NrConfirmDialog(NrConfirmation(stringResource(title), "", stringResource(action),
        enabled = changed && problem == null, field = field),
        NrConfirmEvents({
            events.save(name.text)
            events.dismiss()
        }, events.dismiss, onInput = { name = it }), modifier)
}

@Composable
@ReadOnlyComposable
private fun nameError(problem: CategoryNameProblem?): String? = when (problem) {
    CategoryNameProblem.Taken -> stringResource(R.string.library_shelf_name_taken_error)
    CategoryNameProblem.TooLong -> pluralStringResource(R.plurals.library_shelf_name_too_long,
        MAX_CATEGORY_NAME_LENGTH, MAX_CATEGORY_NAME_LENGTH)
    CategoryNameProblem.Required, null -> null
}

@Composable
internal fun CategoryDeleteDialog(onDismissRequest: () -> Unit, category: String, onDelete: () -> Unit) {
    NrConfirmDialog(NrConfirmation(stringResource(R.string.library_shelf_delete_title),
        stringResource(R.string.library_shelf_delete_confirm, category), stringResource(R.string.common_delete),
        destructive = true), NrConfirmEvents({
            onDelete()
            onDismissRequest()
        }, onDismissRequest))
}
