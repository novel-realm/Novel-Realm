// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/mihon/feature/migration/config/MigrationConfigScreen.kt.
// Modified for Novel Realm: the rows, the drag and the fast scroller of the Nr* kit, with the initial of the source;
// the order of the selected sources is kept on the drop.
package com.novelrealm.mobile.feature.explore.migrationconfig

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.rounded.Deselect
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.badge.Pill
import com.novelrealm.mobile.core.designsystem.button.FloatingButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.button.ScrollFloatingActionButton
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenu
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuSpec
import com.novelrealm.mobile.core.designsystem.placeholder.LoadingScreen
import com.novelrealm.mobile.core.designsystem.reorder.NrReorderState
import com.novelrealm.mobile.core.designsystem.reorder.rememberNrReorderState
import com.novelrealm.mobile.core.designsystem.reorder.reorderHandle
import com.novelrealm.mobile.core.designsystem.reorder.reorderableItem
import com.novelrealm.mobile.core.designsystem.row.NrListRow
import com.novelrealm.mobile.core.designsystem.row.NrRowSpec
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.scroll.VerticalFastScroller
import com.novelrealm.mobile.core.designsystem.spacing.padding
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.avatar.SourceIcon
import com.novelrealm.mobile.core.ui.avatar.SourceIconSize


/** A row of the list: the header of the selected or of the available sources, or a source. */
private sealed interface ConfigRow {
    val key: String

    data class Header(val selected: Boolean) : ConfigRow {
        override val key: String get() = if (selected) "selected-header" else "available-header"
    }

    data class Source(val source: MigrationSource) : ConfigRow {
        override val key: String get() = if (source.selected) "${source.id}" else "available-${source.id}"
    }
}

@Composable
fun MigrationConfigScreen(route: MigrationConfigRoute, navigation: MigrationConfigNavigation,
    modifier: Modifier = Modifier,
    viewModel: MigrationConfigViewModel = viewModel(factory = MigrationConfigViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var sheet by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    val novels = remember(route) { route.ids() }
    val proceed = {
        viewModel.onAction(MigrationConfigAction.SaveSources)

        novels.singleOrNull()?.let(navigation.onSearch) ?: run { sheet = true }
    }

    Scaffold(modifier, bars = ScaffoldBars(topBar = { scroll ->
        AppBar(null, options = AppBarOptions(navigateUp = navigation.onBack, scrollBehavior = scroll,
            actions = { if (!state.isLoading) SelectionActions(viewModel::onAction) }))
    }, floatingActionButton = {
        // As in Mihon, nothing saves the choice before the sources load: it would save an empty one.
        if (!state.isLoading) {
            ScrollFloatingActionButton(FloatingButtonSpec(stringResource(R.string.migration_continue_label),
                Icons.AutoMirrored.Rounded.ArrowForward, proceed), list)
        }
    })) { padding ->
        if (state.isLoading) {
            LoadingScreen(Modifier.padding(padding))
        } else {
            SourceList(state, list, viewModel::onAction, Modifier.fillMaxSize().padding(padding))
        }
    }

    if (sheet) {
        MigrationOptionsSheet(state, viewModel::onAction, MigrationSheetEvents({ sheet = false }) { extraQuery ->
            sheet = false
            navigation.onStart(novels, extraQuery)
        })
    }
}

@Composable
private fun SelectionActions(onAction: (MigrationConfigAction) -> Unit) {
    var overflow by remember { mutableStateOf(false) }
    val select = { selection: SourceSelection -> onAction(MigrationConfigAction.Select(selection)) }

    NrIconButton(NrIconButtonSpec(stringResource(R.string.migration_select_all_label), Icons.Rounded.SelectAll),
        { select(SourceSelection.All) })

    NrIconButton(NrIconButtonSpec(stringResource(R.string.migration_select_none_label), Icons.Rounded.Deselect),
        { select(SourceSelection.None) })

    NrMenu(NrMenuSpec(overflow, listOf(
        NrMenuItemSpec(stringResource(R.string.migration_select_enabled_label), {
            overflow = false
            select(SourceSelection.Enabled)
        }),
        NrMenuItemSpec(stringResource(R.string.migration_select_pinned_label), {
            overflow = false
            select(SourceSelection.Pinned)
        }),
    )), { overflow = false }) {
        val more = stringResource(R.string.common_more_options_description)

        NrIconButton(NrIconButtonSpec(more, Icons.Outlined.MoreVert), { overflow = true })
    }
}

@Composable
private fun SourceList(state: MigrationConfigUiState, list: LazyListState, onAction: (MigrationConfigAction) -> Unit,
    modifier: Modifier = Modifier) {
    val rows = remember(state.sources) { configRows(state) }
    val selectedCount = state.selected.size
    val reorder = rememberNrReorderState(rows, list, ConfigRow::key) { from, to ->
        val last = selectedCount - 1

        onAction(MigrationConfigAction.Reorder((from - 1).coerceIn(0, last), (to - 1).coerceIn(0, last)))
    }

    VerticalFastScroller(list, modifier) {
        LazyColumn(Modifier.fillMaxSize(), state = list) {
            itemsIndexed(reorder.items, key = { _, row -> row.key }) { _, row ->
                when (row) {
                    is ConfigRow.Header -> NrText(NrTextRole.Secondary,
                        stringResource(if (row.selected) R.string.migration_selected_header
                        else R.string.migration_available_header), Modifier.padding(MaterialTheme.padding.medium)
                        .reorderableItem(this, reorder, row.key))
                    is ConfigRow.Source -> SourceRow(row, SourceRowLook(state.showLanguage,
                        row.source.selected && selectedCount > 1, reorder),
                        { onAction(MigrationConfigAction.ToggleSource(row.source.id)) },
                        Modifier.reorderableItem(this, reorder, row.key))
                }
            }
        }
    }
}

/** How a source row looks: its language when the sources are of several, and its handle when it can be dragged. */
private data class SourceRowLook(val showLanguage: Boolean, val draggable: Boolean, val reorder: NrReorderState<*>)

@Composable
private fun SourceRow(row: ConfigRow.Source, look: SourceRowLook, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val entry = row.source.source.entry

    NrListRow(NrRowSpec(entry.name, onClick = onClick), modifier,
        leading = { SourceIcon(entry.name, entry.icon, size = SourceIconSize.compact) },
    ) {
        if (look.showLanguage) Pill(entry.lang.uppercase(), style = MaterialTheme.typography.bodySmall)

        if (look.draggable) {
            Box(Modifier.reorderHandle(look.reorder, row.key)) {
                NrIcon(NrIconSpec(Icons.Rounded.DragHandle, stringResource(R.string.migration_reorder_description)))
            }
        }
    }
}

private fun configRows(state: MigrationConfigUiState): List<ConfigRow> = listOf(true to state.selected,
    false to state.available).filter { (_, sources) -> sources.isNotEmpty() }
    .flatMap { (selected, sources) -> listOf(ConfigRow.Header(selected)) + sources.map { ConfigRow.Source(it) } }
