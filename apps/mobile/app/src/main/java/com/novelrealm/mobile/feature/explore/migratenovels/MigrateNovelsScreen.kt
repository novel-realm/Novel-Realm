// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/browse/migration/manga/
// MigrateMangaScreen.kt and app/src/main/java/eu/kanade/presentation/manga/components/BaseMangaListItem.kt.
// Modified for Novel Realm: the covers of the Nr* kit and its fast scroller; the button shows while novels are
// selected.
package com.novelrealm.mobile.feature.explore.migratenovels

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.button.FloatingButtonSpec
import com.novelrealm.mobile.core.designsystem.button.ScrollFloatingActionButton
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreenCommand
import com.novelrealm.mobile.core.designsystem.placeholder.LoadingScreen
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.scroll.VerticalFastScroller
import com.novelrealm.mobile.core.designsystem.spacing.NrNovelGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.padding
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.lifecycle.ReloadEffect
import com.novelrealm.mobile.core.ui.novel.NovelCover

private const val SELECTED_ALPHA = 0.22f

@Composable
fun MigrateNovelsScreen(navigation: MigrateNovelsNavigation, modifier: Modifier = Modifier,
    viewModel: MigrateNovelsViewModel = viewModel(factory = MigrateNovelsViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    MigrateNovelsContent(state, viewModel::onAction, navigation, modifier)
}

@Composable
internal fun MigrateNovelsContent(state: MigrateNovelsUiState, onAction: (MigrateNovelsAction) -> Unit,
    navigation: MigrateNovelsNavigation, modifier: Modifier = Modifier) {
    val list = rememberLazyListState()
    val clear = { onAction(MigrateNovelsAction.ClearSelection) }

    BackHandler(enabled = state.selectionMode, onBack = clear)
    ReloadEffect(returnsOnly = true) { onAction(MigrateNovelsAction.Reload) }

    Scaffold(modifier, bars = ScaffoldBars(topBar = { scroll ->
        AppBar(state.sourceName, options = AppBarOptions(navigateUp = if (state.selectionMode) clear
            else navigation.onBack, scrollBehavior = scroll))
    }, floatingActionButton = {
        if (state.selectionMode) {
            ScrollFloatingActionButton(FloatingButtonSpec(stringResource(R.string.migration_continue_label),
                Icons.AutoMirrored.Rounded.ArrowForward) {
                val selection = state.novels.map { it.id }.filter { it in state.selection }

                clear()
                navigation.onContinue(selection)
            }, list)
        }
    })) { padding ->
        when {
            state.isLoading -> LoadingScreen(Modifier.padding(padding))
            state.error != null -> EmptyScreen(checkNotNull(state.error).resolve(), Modifier.padding(padding), listOf(
                EmptyScreenCommand(stringResource(R.string.common_retry), Icons.Outlined.Refresh) {
                    onAction(MigrateNovelsAction.Reload)
                },
            ))
            state.isEmpty -> EmptyScreen(stringResource(R.string.migration_novels_empty), Modifier.padding(padding))
            else -> {
                val toggle = { novelId: Long -> onAction(MigrateNovelsAction.ToggleSelection(novelId)) }

                NovelList(state, list, NovelListEvents(toggle, navigation.onOpenNovel), Modifier.padding(padding))
            }
        }
    }
}

/** What a row does: a tap toggles the novel in the selection, a tap on its cover opens its page. */
private data class NovelListEvents(val onToggle: (novelId: Long) -> Unit, val onOpen: (novelId: Long) -> Unit)

@Composable
private fun NovelList(state: MigrateNovelsUiState, list: LazyListState, events: NovelListEvents,
    modifier: Modifier = Modifier) {
    VerticalFastScroller(list, modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = list) {
            items(state.novels, key = { it.id }) { novel ->
                MigratableNovelRow(novel, novel.id in state.selection, { events.onToggle(novel.id) },
                    { events.onOpen(novel.id) })
            }
        }
    }
}

@Composable
private fun MigratableNovelRow(novel: MigratableNovel, selected: Boolean, onClick: () -> Unit,
    onClickCover: () -> Unit) {
    val background = if (selected) MaterialTheme.colorScheme.secondary.copy(alpha = SELECTED_ALPHA)
        else MaterialTheme.colorScheme.background

    Row(Modifier.fillMaxWidth().background(background).selectable(selected, onClick = onClick)
        .heightIn(min = NrSize.row)
        .padding(horizontal = MaterialTheme.padding.medium, vertical = MaterialTheme.padding.small),
        verticalAlignment = Alignment.CenterVertically) {
        NovelCover(novel.cover, novel.title,
            Modifier.width(NrNovelGeometry.compactCover).clickable(onClick = onClickCover))

        NrText(NrTextRole.Secondary, novel.title, Modifier.weight(1f).padding(start = MaterialTheme.padding.medium),
            NrTextOptions(maxLines = 2, overflow = TextOverflow.Ellipsis))
    }
}
