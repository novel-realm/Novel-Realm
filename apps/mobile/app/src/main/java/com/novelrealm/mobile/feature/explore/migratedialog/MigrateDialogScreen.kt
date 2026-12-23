// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/mihon/feature/migration/dialog/MigrateMangaDialog.kt.
// Modified for Novel Realm: a dialog of the back stack, which every screen that offers a migration opens; the reason a
// move failed shows in it.
package com.novelrealm.mobile.feature.explore.migratedialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.dialog.NrDialogPane
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgress
import com.novelrealm.mobile.core.designsystem.settingsitem.CheckboxItem
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.navigation.MoveWhenResumed
import com.novelrealm.mobile.feature.explore.migrationdialogs.label

@Composable
fun MigrateDialogScreen(navigation: MigrateDialogNavigation, modifier: Modifier = Modifier,
    viewModel: MigrateDialogViewModel = viewModel(factory = MigrateDialogViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    MoveWhenResumed(state.isMigrated) { navigation.onMigrated() }

    MigrateDialogContent(state, viewModel::onAction, navigation.onShow, modifier)
}

/** Mihon's dialog of one migration: the data to include, then « Show », « Copy » or « Migrate ». */
@Composable
internal fun MigrateDialogContent(state: MigrateDialogUiState, onAction: (MigrateDialogAction) -> Unit,
    onShow: () -> Unit, modifier: Modifier = Modifier) {
    if (state.isMigrating || state.isMigrated) {
        NrDialogPane(stringResource(R.string.migration_list_title), modifier) {
            NrProgress(null, Modifier.fillMaxWidth())
        }

        return
    }

    NrDialogPane(stringResource(R.string.migration_what_to_include_title), modifier) {
        Column {
            state.applicableFlags.forEach { flag ->
                CheckboxItem(stringResource(flag.label), flag in state.selectedFlags) {
                    onAction(MigrateDialogAction.ToggleFlag(flag))
                }
            }
        }

        state.error?.let { error ->
            NrText(NrTextRole.Secondary, error.resolve(), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                NrTextOptions(color = MaterialTheme.colorScheme.error))
        }

        NrButton(NrButtonSpec(stringResource(R.string.migration_migrate_label)),
            { onAction(MigrateDialogAction.Migrate(copy = false)) }, Modifier.fillMaxWidth())
        NrButton(NrButtonSpec(stringResource(R.string.migration_copy_label), NrButtonKind.Secondary),
            { onAction(MigrateDialogAction.Migrate(copy = true)) }, Modifier.fillMaxWidth())
        NrButton(NrButtonSpec(stringResource(R.string.common_open_novel), NrButtonKind.Text), onShow,
            Modifier.fillMaxWidth())
    }
}
