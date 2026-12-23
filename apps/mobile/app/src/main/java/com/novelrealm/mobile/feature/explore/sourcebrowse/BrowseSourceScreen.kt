// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/browse/source/browse/
// BrowseSourceScreen.kt, app/src/main/java/eu/kanade/presentation/browse/components/BrowseSourceToolbar.kt and
// app/src/main/java/eu/kanade/presentation/browse/BrowseSourceScreen.kt (MissingSourceScreen).
// Modified for Novel Realm: the bar, the chips and the sheet of the Nr* kit; the WebView is an action of the bar; the
// bar keeps its back arrow and title while the source loads or is missing.
package com.novelrealm.mobile.feature.explore.sourcebrowse

import android.content.res.Configuration
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.compose.collectAsLazyPagingItems
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.source.browse.SourceListing
import com.novelrealm.mobile.core.designsystem.appbar.AppBarTitle
import com.novelrealm.mobile.core.designsystem.appbar.SearchToolbar
import com.novelrealm.mobile.core.designsystem.appbar.SearchToolbarOptions
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.chip.NrFilterChip
import com.novelrealm.mobile.core.designsystem.chip.NrTogglePill
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreenCommand
import com.novelrealm.mobile.core.designsystem.placeholder.LoadingScreen
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.spacing.padding
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.ui.lifecycle.ReloadEffect
import com.novelrealm.mobile.feature.explore.favorite.FavoriteDialog
import com.novelrealm.mobile.feature.explore.favorite.FavoriteEvents
import com.novelrealm.mobile.feature.explore.novelgrid.DisplayMenu
import com.novelrealm.mobile.feature.explore.novelgrid.NovelGridDisplay
import com.novelrealm.mobile.feature.explore.novelgrid.SourceNovelGrid
import com.novelrealm.mobile.feature.explore.novelgrid.SourcePageFeedback
import com.novelrealm.mobile.feature.explore.sourcefilter.SourceFilterEvents
import com.novelrealm.mobile.feature.explore.sourcefilter.SourceFilterSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseSourceScreen(navigation: BrowseSourceNavigation, modifier: Modifier = Modifier,
    viewModel: BrowseSourceViewModel = viewModel(factory = BrowseSourceViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val novels = state.novels.collectAsLazyPagingItems()
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val source = state.source
    val openWebView = source?.homeUrl?.let { url -> { navigation.onOpenWebView(url, source.name) } }
    val onAction = viewModel::onAction
    val haptics = rememberNrHaptics()

    ReloadEffect(returnsOnly = true) { onAction(BrowseSourceAction.ReadColumns) }

    val bar: @Composable (TopAppBarScrollBehavior) -> Unit = { scroll ->
        BrowseSourceBar(state, BrowseSourceBarActions(navigation.onBack, openWebView, onAction), scroll)
    }

    Scaffold(modifier, bars = ScaffoldBars(bar, snackbarHost = { SourcePageFeedback(novels) })) { padding ->
        val missing = state.missing

        when {
            missing != null -> MissingSourceScreen(missing, Modifier.padding(padding)) { key ->
                onAction(BrowseSourceAction.AddExtension(key))
            }

            source == null -> LoadingScreen(Modifier.padding(padding))
            else -> SourceNovelGrid(novels, NovelGridDisplay(state.layout, state.columns.count(landscape),
                navigation.onOpenNovel, openWebView, state.hideInLibraryItems) { novel ->
                haptics.longPress()
                onAction(BrowseSourceAction.Hold(novel))
            }, Modifier.padding(padding))
        }
    }

    state.favorite.question?.let { question ->
        FavoriteDialog(question, FavoriteEvents(
            onRemove = { onAction(BrowseSourceAction.ConfirmRemoval) },
            onAddDuplicate = { onAction(BrowseSourceAction.AddDuplicate(it)) },
            onChoose = { asked, ids -> onAction(BrowseSourceAction.ChooseCategories(asked, ids)) },
            onDismiss = { onAction(BrowseSourceAction.DismissDialog) },
            onOpenNovel = navigation.onOpenNovel,
            onMigrate = navigation.onMigrate,
            onEditCategories = navigation.onEditCategories,
        ))
    }

    if (state.filtersShown) {
        SourceFilterSheet(state.filters, SourceFilterEvents(
            onDismiss = { onAction(BrowseSourceAction.ShowFilters(false)) },
            onReset = { onAction(BrowseSourceAction.ResetFilters) },
            onFilter = { onAction(BrowseSourceAction.ApplyFilters) },
            onUpdate = { onAction(BrowseSourceAction.UpdateFilters(it)) },
        ))
    }
}

/** Mihon's MissingSourceScreen, with the way out: the extension that gives the source, while the index lists it. */
@Composable
private fun MissingSourceScreen(missing: MissingSource, modifier: Modifier = Modifier, onAdd: (String) -> Unit) {
    val add = missing.extensionKey?.let { key ->
        EmptyScreenCommand(stringResource(R.string.explore_extension_add_label), Icons.Outlined.Add) { onAdd(key) }
    }

    EmptyScreen(stringResource(R.string.explore_source_not_installed_message, missing.label), modifier,
        listOfNotNull(add))
}

/** What the bar does besides the actions of the ViewModel: go back, and open the site in the WebView. */
private data class BrowseSourceBarActions(
    val onBack: () -> Unit,
    val openWebView: (() -> Unit)?,
    val onAction: (BrowseSourceAction) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowseSourceBar(state: BrowseSourceUiState, actions: BrowseSourceBarActions,
    scroll: TopAppBarScrollBehavior) {
    val onAction = actions.onAction
    val browsable = state.source != null

    Column {
        SearchToolbar(state.toolbarQuery, { onAction(BrowseSourceAction.ChangeQuery(it)) },
            options = SearchToolbarOptions(titleContent = { AppBarTitle(state.source?.name ?: state.missing?.name) },
                navigateUp = actions.onBack, searchEnabled = browsable,
                onSearch = { onAction(BrowseSourceAction.Search(it)) }, scrollBehavior = scroll, actions = {
                    if (browsable) DisplayMenu(state.layout) { onAction(BrowseSourceAction.SetLayout(it)) }
                    actions.openWebView?.let { open ->
                        NrIconButton(NrIconButtonSpec(stringResource(R.string.explore_open_webview_label),
                            Icons.Outlined.Public), open)
                    }
                }))

        ListingChips(state, onAction)
        NrDivider()
    }
}

@Composable
private fun ListingChips(state: BrowseSourceUiState, onAction: (BrowseSourceAction) -> Unit) {
    val source = state.source ?: return

    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = MaterialTheme.padding.small),
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)) {
        ListingChip(stringResource(R.string.explore_listing_popular_label), Icons.Rounded.Favorite,
            state.listing == SourceListing.Popular) { onAction(BrowseSourceAction.SelectListing(latest = false)) }

        if (source.supportsLatest) {
            ListingChip(stringResource(R.string.explore_listing_latest_label), Icons.Rounded.Verified,
                state.listing == SourceListing.Latest) { onAction(BrowseSourceAction.SelectListing(latest = true)) }
        }

        if (state.filters.isNotEmpty()) {
            ListingChip(stringResource(R.string.common_filter_label), Icons.Outlined.FilterList, state.searching) {
                onAction(BrowseSourceAction.ShowFilters(true))
            }
        }
    }
}

@Composable
private fun ListingChip(label: String, icon: ImageVector, selected: Boolean, select: () -> Unit) {
    NrFilterChip(NrTogglePill(label, selected), select, icon = icon)
}
