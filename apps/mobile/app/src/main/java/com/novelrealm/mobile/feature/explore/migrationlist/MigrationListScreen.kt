// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/mihon/feature/migration/list/MigrationListScreen.kt and
// MigrationListScreenContent.kt.
// Modified for Novel Realm: the bar and the actions of the Nr* kit, and its fast scroller; the list closes when its
// state says it is finished, in place of Mihon's event.
package com.novelrealm.mobile.feature.explore.migrationlist

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CopyAll
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreenCommand
import com.novelrealm.mobile.core.designsystem.placeholder.LoadingScreen
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.scroll.VerticalFastScroller
import com.novelrealm.mobile.core.designsystem.spacing.padding
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.feature.explore.migrationdialogs.MigrateAllDialog
import com.novelrealm.mobile.feature.explore.migrationdialogs.MigrateAllPrompt
import com.novelrealm.mobile.feature.explore.migrationdialogs.MigrationExitDialog
import com.novelrealm.mobile.feature.explore.migrationdialogs.MigrationProgressDialog

@Composable
fun MigrationListScreen(navigation: MigrationListNavigation, modifier: Modifier = Modifier,
    viewModel: MigrationListViewModel = viewModel(factory = MigrationListViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    if (!state.isLoading) {
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            navigation.takePick()?.let { (novelId, targetId) ->
                viewModel.onAction(MigrationListAction.PickFromSource(novelId, targetId))
            }
        }
    }

    MigrationListContent(state, viewModel::onAction, navigation, modifier)
}

@Composable
internal fun MigrationListContent(state: MigrationListUiState, onAction: (MigrationListAction) -> Unit,
    navigation: MigrationListNavigation, modifier: Modifier = Modifier) {

    SideEffect(state.finished) { if (state.finished) navigation.onBack() }
    BackHandler(enabled = state.error == null) { onAction(MigrationListAction.ShowExitDialog) }

    Scaffold(modifier, bars = ScaffoldBars(topBar = { scroll ->
        val title = if (state.items.isEmpty()) stringResource(R.string.migration_list_title)
            else stringResource(R.string.migration_list_progress_title, state.finishedCount, state.items.size)

        AppBar(title, options = AppBarOptions(scrollBehavior = scroll, actions = { ListActions(state, onAction) }))
    })) { padding ->
        when {
            state.isLoading -> LoadingScreen(Modifier.padding(padding))
            state.error != null -> EmptyScreen(checkNotNull(state.error).resolve(), Modifier.padding(padding), listOf(
                EmptyScreenCommand(stringResource(R.string.common_retry), Icons.Outlined.Refresh) {
                    onAction(MigrationListAction.Retry)
                },
            ))
            else -> MigrationList(state, navigation, onAction, padding)
        }
    }

    MigrationListDialogs(state.dialog, navigation, onAction)
}

@Composable
private fun ListActions(state: MigrationListUiState, onAction: (MigrationListAction) -> Unit) {
    val single = state.items.size == 1
    val ready = if (state.migrationComplete) NrButtonStatus.Ready else NrButtonStatus.Disabled

    NrIconButton(NrIconButtonSpec(stringResource(R.string.migration_copy_label),
        if (single) Icons.Rounded.ContentCopy else Icons.Rounded.CopyAll, state = ready),
        { onAction(MigrationListAction.ShowMigrateDialog(copy = true)) })

    NrIconButton(NrIconButtonSpec(stringResource(R.string.migration_migrate_label),
        if (single) Icons.Rounded.Check else Icons.Rounded.DoneAll, state = ready),
        { onAction(MigrationListAction.ShowMigrateDialog(copy = false)) })
}

@Composable
private fun MigrationList(state: MigrationListUiState, navigation: MigrationListNavigation,
    onAction: (MigrationListAction) -> Unit, padding: PaddingValues) {
    val list = rememberLazyListState()

    VerticalFastScroller(list, Modifier.fillMaxSize().padding(padding).padding(top = MaterialTheme.padding.small)) {
        LazyColumn(Modifier.fillMaxSize(), state = list) {
            items(state.items, key = { it.id }) { item ->
                val match = (item.result as? MatchResult.Found)?.candidate

                MigrationRow(item, MigrationRowActions(
                    openCurrent = { navigation.onOpenNovel(item.id) },
                    openMatch = { match?.let { navigation.onOpenSourceNovel(it.novel.id) } },
                    searchManually = { navigation.onSearchManually(item.id) },
                    onAction = onAction,
                ), Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun MigrationListDialogs(dialog: MigrationListDialog?, navigation: MigrationListNavigation,
    onAction: (MigrationListAction) -> Unit) {
    val dismiss = { onAction(MigrationListAction.DismissDialog) }

    when (dialog) {
        is MigrationListDialog.Migrate -> MigrateAllDialog(MigrateAllPrompt(dialog.copy, dialog.total, dialog.skipped),
            { onAction(MigrationListAction.MigrateAll(dialog.copy)) }, dismiss)
        is MigrationListDialog.Progress -> MigrationProgressDialog(dialog.progress,
            { onAction(MigrationListAction.CancelMigrate) })
        MigrationListDialog.Exit -> MigrationExitDialog(navigation.onBack, dismiss)
        null -> Unit
    }
}
