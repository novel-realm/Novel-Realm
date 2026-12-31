// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/more/settings/screen/advanced/
// ClearDatabaseScreen.kt.
// Modified for Novel Realm: built on the kit, the switch of the dialog moved to the top of the list, the deletion a
// button under it.
package com.novelrealm.mobile.feature.settings.cleardatabase

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.sourcedb.StoredSource
import com.novelrealm.mobile.core.designsystem.appbar.SelectionScopeActions
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.choice.NrCheckRow
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceRow
import com.novelrealm.mobile.core.designsystem.choice.NrSwitchRow
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmDialog
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmEvents
import com.novelrealm.mobile.core.designsystem.dialog.NrConfirmation
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrCompactMessage
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrPhase
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.notice.NrToast
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout

@Composable
internal fun ClearDatabaseScreen(navigation: ClearDatabaseNavigation, modifier: Modifier = Modifier,
    viewModel: ClearDatabaseViewModel = viewModel(factory = ClearDatabaseViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    ClearDatabaseContent(state, viewModel::onAction, navigation, modifier)
}

@Composable
internal fun ClearDatabaseContent(state: ClearDatabaseUiState, onAction: (ClearDatabaseAction) -> Unit,
    navigation: ClearDatabaseNavigation, modifier: Modifier = Modifier) {
    val top = NrTopBarSpec(stringResource(R.string.settings_clear_database_label), navigation.onBack) {
        if (!state.isLoading && state.items.isNotEmpty()) {
            SelectionScopeActions({ onAction(ClearDatabaseAction.SelectAll) },
                onInvert = { onAction(ClearDatabaseAction.InvertSelection) })
        }
    }

    val frame = NrFrame.Detail(top, bottomBar = {
        if (!state.isLoading && state.items.isNotEmpty()) {
            DeleteButton(state) { onAction(ClearDatabaseAction.ShowConfirmation) }
        }
    })

    NrToast(state.notices) { onAction(ClearDatabaseAction.NoticeShown(it)) }
    NrScreen(frame, NrScreenFeedback(phaseOf(state)), modifier) { padding ->
        SourceList(state, onAction, padding, Modifier.fillMaxSize())
    }

    if (state.confirming) {
        val events = NrConfirmEvents({ onAction(ClearDatabaseAction.Clear) },
            { onAction(ClearDatabaseAction.HideConfirmation) })

        NrConfirmDialog(NrConfirmation(stringResource(R.string.clear_database_confirm_title),
            stringResource(R.string.clear_database_confirm_message), stringResource(R.string.common_delete),
            stringResource(R.string.common_cancel), destructive = true, busy = state.clearing), events)
    }
}

private fun phaseOf(state: ClearDatabaseUiState): NrPhase =
    if (state.isLoading) NrPhase.Loading() else NrPhase.Content

@Composable
private fun SourceList(state: ClearDatabaseUiState, onAction: (ClearDatabaseAction) -> Unit, padding: PaddingValues,
    modifier: Modifier = Modifier) {
    LazyColumn(modifier, contentPadding = padding) {
        item(key = "keep") {
            NrSwitchRow(NrChoiceRow(stringResource(R.string.clear_database_keep_read_label)), state.keepRead,
                { onAction(ClearDatabaseAction.SetKeepRead(it)) })
        }

        if (state.items.isEmpty()) {
            item { NrCompactMessage(NrMessage(stringResource(R.string.clear_database_empty_title),
                stringResource(R.string.clear_database_empty_message))) }
        }

        items(state.items, key = { it.id }) { item ->
            val count = pluralStringResource(R.plurals.clear_database_source_count, item.count.toInt(),
                item.count.toInt())
            val checked = ToggleableState(item.id in state.selection)

            NrCheckRow(NrChoiceRow(item.source.visualName, count), checked,
                { onAction(ClearDatabaseAction.Toggle(item.id)) })
        }
    }
}

@Composable
private fun DeleteButton(state: ClearDatabaseUiState, onDelete: () -> Unit) {
    val status = if (state.selection.isEmpty()) NrButtonStatus.Disabled else NrButtonStatus.Ready

    NrButton(NrButtonSpec(stringResource(R.string.common_delete), NrButtonKind.Destructive, status), onDelete,
        Modifier.fillMaxWidth().padding(NrLayout.rowPadding))
}

// Mihon's visual name: two languages of one site read apart
private val StoredSource.visualName: String
    get() = if (language.isEmpty()) name else "$name (${language.uppercase()})"
