// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/history/components/HistoryDialogs.kt
// and the dialogs of app/src/main/java/eu/kanade/tachiyomi/ui/history/HistoryTab.kt.
// Modified for Novel Realm: drawn with the design kit; the heart's dialogs in HistoryFavoritePanel; no migration
// dialog yet, a duplicate opening its own page instead.
package com.novelrealm.mobile.feature.history.overview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.choice.NrCheckRow
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceRow
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmDialog
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmEvents
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmation
import com.novelrealm.mobile.feature.history.favorite.HistoryFavoriteLinks
import com.novelrealm.mobile.feature.history.favorite.HistoryFavoritePanel

/** The dialog History holds, if any; the links lead out of the heart's dialogs. */
@Composable
internal fun HistoryDialogs(dialog: HistoryDialog?, onAction: (HistoryAction) -> Unit, links: HistoryChrome) {
    val dismiss = { onAction(HistoryAction.DismissDialog) }

    when (dialog) {
        is HistoryDialog.Delete -> HistoryDeleteDialog(dismiss) { everything ->
            onAction(HistoryAction.Remove(dialog.history, everything))
        }
        HistoryDialog.DeleteAll -> HistoryDeleteAllDialog(dismiss) { onAction(HistoryAction.RemoveAll) }
        is HistoryDialog.Favorite -> HistoryFavoritePanel(dialog.novelId, HistoryFavoriteLinks(onDone = dismiss,
            onOpenNovel = { onAction(HistoryAction.OpenNovel(it)) }, onOpenCategories = links.onOpenCategories,
            onMigrate = { links.onMigrate(it, dialog.novelId) }))
        null -> Unit
    }
}

/** Mihon's removal of a reading, with its box to reset every chapter of the novel instead. */
@Composable
internal fun HistoryDeleteDialog(onDismissRequest: () -> Unit, onDelete: (Boolean) -> Unit) {
    var removeEverything by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.history_remove_title)
    val prompt = NrConfirmation(title, stringResource(R.string.history_remove_message), title, destructive = true)

    NrConfirmDialog(prompt, NrConfirmEvents({
        onDelete(removeEverything)
        onDismissRequest()
    }, onDismissRequest)) {
        NrCheckRow(NrChoiceRow(stringResource(R.string.history_clear_novel_description)),
            ToggleableState(removeEverything), { removeEverything = !removeEverything })
    }
}

/** Mihon's question before the whole History is cleared. */
@Composable
internal fun HistoryDeleteAllDialog(onDismissRequest: () -> Unit, onDelete: () -> Unit) {
    val prompt = NrConfirmation(stringResource(R.string.history_clear_all_title),
        stringResource(R.string.history_clear_all_confirm), stringResource(R.string.history_clear_all_label),
        destructive = true)

    NrConfirmDialog(prompt, NrConfirmEvents({
        onDelete()
        onDismissRequest()
    }, onDismissRequest))
}
