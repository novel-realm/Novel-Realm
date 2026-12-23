// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/updates/UpdatesFilterDialog.kt.
// Modified for Novel Realm: a panel that obtains its view model; drawn with the design kit's TabbedDialog and
// TriStateItem; no excluded-scanlator filter.
package com.novelrealm.mobile.feature.updates.filter

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.placeholder.LoadingScreen
import com.novelrealm.mobile.core.designsystem.settingsitem.FilterChoice
import com.novelrealm.mobile.core.designsystem.settingsitem.TriStateItem
import com.novelrealm.mobile.core.designsystem.sheet.TabbedDialog
import com.novelrealm.mobile.core.designsystem.sheet.TabbedDialogPaddings
import com.novelrealm.mobile.core.designsystem.spacing.NrNovelGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.spacing.padding
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.preference.checkbox.TriStateFilter

/** Mihon's filter sheet of Updates: the state of the chapters, then the categories of their novels. */
@Composable
fun UpdatesFilterPanel(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UpdatesSettingsViewModel = viewModel(factory = UpdatesSettingsViewModel.Factory),
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()

    UpdatesFilterDialog(ui, viewModel::onAction, onDismissRequest, modifier)
}

@Composable
internal fun UpdatesFilterDialog(ui: UpdatesSettingsUiState, onAction: (UpdatesSettingsAction) -> Unit,
    onDismissRequest: () -> Unit, modifier: Modifier = Modifier) {
    val titles = listOf(stringResource(R.string.common_filter_label), stringResource(R.string.updates_categories_label))

    TabbedDialog(onDismissRequest, titles, modifier) { page ->
        Column(Modifier.padding(vertical = TabbedDialogPaddings.Vertical).verticalScroll(rememberScrollState())) {
            when (page) {
                0 -> FilterSheet(ui, onAction)
                else -> CategoryFilterSheet(ui.categories, onAction)
            }
        }
    }
}

@Composable
private fun FilterSheet(ui: UpdatesSettingsUiState, onAction: (UpdatesSettingsAction) -> Unit) {
    val toggle = { filter: UpdatesFilterKind -> onAction(UpdatesSettingsAction.Toggle(filter)) }

    Column {
        TriStateItem(stringResource(R.string.updates_filter_downloaded_label), ui.downloaded.choice, {
            toggle(UpdatesFilterKind.Downloaded)
        })

        TriStateItem(stringResource(R.string.updates_filter_unread_label), ui.unread.choice, {
            toggle(UpdatesFilterKind.Unread)
        })

        TriStateItem(stringResource(R.string.updates_filter_started_label), ui.started.choice, {
            toggle(UpdatesFilterKind.Started)
        })

        TriStateItem(stringResource(R.string.updates_filter_bookmarked_label), ui.bookmarked.choice, {
            toggle(UpdatesFilterKind.Bookmarked)
        })
    }
}

@Composable
private fun CategoryFilterSheet(categories: List<UpdatesCategoryFilter>?, onAction: (UpdatesSettingsAction) -> Unit) {
    Column {
        NrText(NrTextRole.Inherit, stringResource(R.string.updates_categories_details), Modifier.fillMaxWidth()
            .padding(horizontal = NrSpace.xxl, vertical = NrNovelGeometry.filterInset))

        NrDivider(Modifier.padding(MaterialTheme.padding.extraSmall))

        if (categories == null) {
            LoadingScreen(Modifier.padding(MaterialTheme.padding.medium))
        } else {
            categories.forEach { category ->
                val name = category.name.ifEmpty { stringResource(R.string.library_default_shelf_label) }

                TriStateItem(name, category.state.choice, {
                    onAction(UpdatesSettingsAction.CycleCategory(category.key))
                })
            }
        }
    }
}

private val TriStateFilter.choice: FilterChoice
    get() = when (this) {
        TriStateFilter.DISABLED -> FilterChoice.Any
        TriStateFilter.ENABLED_IS -> FilterChoice.Include
        TriStateFilter.ENABLED_NOT -> FilterChoice.Exclude
    }
