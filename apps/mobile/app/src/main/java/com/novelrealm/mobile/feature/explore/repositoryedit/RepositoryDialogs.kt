// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 762f71d, app/src/main/java/eu/kanade/presentation/more/settings/screen/browse/
// components/ExtensionStoresDialogs.kt.
// Modified for Novel Realm: the confirmation of the kit; one dialog for a link the member types and for the one that
// opened the app, which only the member may add.
package com.novelrealm.mobile.feature.explore.repositoryedit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmDialog
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmEvents
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmation
import com.novelrealm.mobile.core.designsystem.field.NrFieldKind
import com.novelrealm.mobile.core.designsystem.field.NrFieldModel
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve

/** Why the last [link] tried was not added; [attempt] tells two tries of the same link apart. */
data class RefusedLink(val link: String, val reason: UiText, val attempt: Int)

/** What the dialog starts from: the [links] already there, the [offered] one it asks about, and how the add goes. */
internal data class RepositoryEntry(val links: List<String>, val offered: String?, val adding: Boolean,
    val refused: RefusedLink?)

@Composable
internal fun RepositoryAddDialog(entry: RepositoryEntry, onDismissRequest: () -> Unit, modifier: Modifier = Modifier,
    onAdd: (String) -> Unit) {
    val offered = entry.offered
    var typed by rememberSaveable(offered, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(offered.orEmpty()))
    }

    val link = typed.text.trim()
    // The repository joins the others a moment before the dialog that adds it closes.
    val taken = !entry.adding && link in entry.links
    val error = if (taken) stringResource(R.string.explore_repository_taken_error)
        else entry.refused?.takeIf { it.link == link }?.reason?.resolve()
    val field = NrFieldModel(typed, stringResource(R.string.explore_repository_link_label), NrFieldKind.Link)
    val prompt = NrConfirmation(stringResource(R.string.explore_repository_add_title),
        if (offered == null) "" else stringResource(R.string.explore_repository_offered_confirm),
        stringResource(R.string.explore_extension_add_label), enabled = link.isNotEmpty() && !taken,
        busy = entry.adding, closable = true, error = error, attempt = entry.refused?.attempt ?: 0,
        field = if (offered == null) field.copy(help = stringResource(R.string.library_shelf_required))
            else field.copy(readOnly = true, lines = 1..Int.MAX_VALUE))

    NrConfirmDialog(prompt, NrConfirmEvents({ onAdd(link) }, onDismissRequest, onInput = { typed = it }), modifier)
}

@Composable
internal fun RepositoryRemoveDialog(title: String, link: String, onDismissRequest: () -> Unit, onRemove: () -> Unit) {
    NrConfirmDialog(NrConfirmation(stringResource(R.string.explore_repository_remove_title),
        stringResource(R.string.explore_repository_remove_confirm, title, link),
        stringResource(R.string.explore_extension_remove_label), destructive = true), NrConfirmEvents({
            onRemove()
            onDismissRequest()
        }, onDismissRequest))
}
