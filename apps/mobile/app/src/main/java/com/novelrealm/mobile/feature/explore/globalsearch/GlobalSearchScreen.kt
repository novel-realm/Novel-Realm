// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/browse/GlobalSearchScreen.kt and
// components/GlobalSearchToolbar.kt.
// Modified for Novel Realm: the bar and the chips of the Nr* kit, the chips on the colour of the bar; with no source to
// search, the screen says so; at its top, the list stays there while the rows reorder. The search of a migration,
// Mihon's MigrateSearchScreen, shows the same content without the filter of the sources.
package com.novelrealm.mobile.feature.explore.globalsearch

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.appbar.SearchToolbar
import com.novelrealm.mobile.core.designsystem.appbar.SearchToolbarOptions
import com.novelrealm.mobile.core.designsystem.appbar.pageChromeColor
import com.novelrealm.mobile.core.designsystem.chip.NrFilterChip
import com.novelrealm.mobile.core.designsystem.chip.NrTogglePill
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgress
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.scroll.StayAtTopEffect
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.padding
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.designsystem.surface.NrVerticalDivider

@Composable
fun GlobalSearchScreen(navigation: GlobalSearchNavigation, modifier: Modifier = Modifier,
    viewModel: GlobalSearchViewModel = viewModel(factory = GlobalSearchViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    GlobalSearchContent(state, navigation, viewModel::onAction, modifier)
}

@Composable
internal fun GlobalSearchContent(state: GlobalSearchUiState, navigation: GlobalSearchNavigation,
    onAction: (GlobalSearchAction) -> Unit, modifier: Modifier = Modifier) {
    val query by rememberUpdatedState(state.searchQuery)
    val results = remember(navigation, state.picking, state.currentSourceId) {
        val openSource: ((Long) -> Unit)? = if (state.picking) null
            else { sourceId -> navigation.onOpenSource(sourceId, query.orEmpty().trim()) }

        ResultLinks(openSource, navigation.onOpenNovel, navigation.onHoldNovel ?: navigation.onOpenNovel,
            state.currentSourceId)
    }

    Scaffold(modifier, bars = ScaffoldBars(topBar = { scroll ->
        GlobalSearchToolbar(state, navigation.onBack, onAction, scroll)
    })) { padding ->
        if (state.noSources) {
            val message = when {
                state.picking -> R.string.explore_global_search_no_targets_empty
                state.anyAdded -> R.string.explore_global_search_no_sources_empty
                else -> R.string.explore_sources_empty
            }

            EmptyScreen(stringResource(message), Modifier.padding(padding))
        } else {
            val list = rememberLazyListState()
            StayAtTopEffect(list, state.shownItems.map { it.source.id })

            LazyColumn(state = list, contentPadding = padding) {
                items(state.shownItems, key = { it.source.id }) { search ->
                    GlobalSearchResultItem(search, results, Modifier.animateItem())
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GlobalSearchToolbar(state: GlobalSearchUiState, onBack: () -> Unit, onAction: (GlobalSearchAction) -> Unit,
    scroll: TopAppBarScrollBehavior) {
    Column(Modifier.fillMaxWidth().background(pageChromeColor())) {
        Box {
            SearchToolbar(state.searchQuery, { onAction(GlobalSearchAction.ChangeQuery(it.orEmpty())) },
                options = SearchToolbarOptions(navigateUp = onBack, onClickCloseSearch = onBack,
                    searchEnabled = state.searchQuery != null,
                    placeholderText = stringResource(R.string.explore_global_search_hint),
                    onSearch = { onAction(GlobalSearchAction.Search) }, scrollBehavior = scroll))

            if (state.progress in 1..<state.total) {
                NrProgress(progress = { state.progress / state.total.toFloat() },
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth())
            }
        }

        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = MaterialTheme.padding.small),
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
            verticalAlignment = Alignment.CenterVertically) {
            if (!state.picking) {
                SearchChip(stringResource(R.string.explore_pinned_header), Icons.Outlined.PushPin, state.pinnedOnly) {
                    onAction(GlobalSearchAction.SetPinnedOnly(true))
                }

                SearchChip(stringResource(R.string.explore_global_search_all_label), Icons.Outlined.DoneAll,
                    !state.pinnedOnly) { onAction(GlobalSearchAction.SetPinnedOnly(false)) }

                NrVerticalDivider(Modifier.height(NrSize.iconState))
            }

            SearchChip(stringResource(R.string.explore_global_search_has_results_label), Icons.Outlined.FilterList,
                state.onlyShowHasResults) { onAction(GlobalSearchAction.ToggleHasResults) }
        }

        NrDivider()
    }
}

@Composable
private fun SearchChip(label: String, icon: ImageVector, selected: Boolean, select: () -> Unit) {
    NrFilterChip(NrTogglePill(label, selected), select, icon = icon)
}
