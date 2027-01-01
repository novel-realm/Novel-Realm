// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/browse/BrowseTab.kt and
// presentation-core TabbedScreen.kt.
// Modified for Novel Realm: the tabs Sources, Extensions and Migrate under the bar of the shell with its bell; the tab
// the shell asks to bring to its top is the one shown.
package com.novelrealm.mobile.feature.explore.catalog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.appbar.AppBarTitle
import com.novelrealm.mobile.core.designsystem.appbar.SearchToolbar
import com.novelrealm.mobile.core.designsystem.appbar.SearchToolbarOptions
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuButton
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.notice.NrToast
import com.novelrealm.mobile.core.designsystem.pager.NrPagerTabRow
import com.novelrealm.mobile.core.designsystem.pager.NrPagerTabs
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldOptions
import com.novelrealm.mobile.core.designsystem.tabs.CountedTab
import com.novelrealm.mobile.core.ui.notification.NotificationBell
import com.novelrealm.mobile.feature.explore.extensions.ExtensionsAction
import com.novelrealm.mobile.feature.explore.extensions.ExtensionsList
import com.novelrealm.mobile.feature.explore.extensions.ExtensionsNavigation
import com.novelrealm.mobile.feature.explore.extensions.ExtensionsViewModel
import com.novelrealm.mobile.feature.explore.migratesources.MigrateSourcesNavigation
import com.novelrealm.mobile.feature.explore.migratesources.MigrateSourcesPanel
import com.novelrealm.mobile.feature.explore.sources.SourcesNavigation
import com.novelrealm.mobile.feature.explore.sources.SourcesPanel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter

private val NoInsets = WindowInsets(0, 0, 0, 0)

/**
 * Explorer, as Mihon's Browse: added sources, extensions from the index and repositories, and sources of
 * the library to migrate from. The search of the bar is the Extensions tab's, as in Mihon; the Sources tab searches
 * every source from its global search.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(navigation: ExploreNavigation, modifier: Modifier = Modifier,
    extensionsModel: ExtensionsViewModel = viewModel(factory = ExtensionsViewModel.Factory)) {
    val pager = rememberPagerState { ExploreTab.entries.size }
    val extensions by extensionsModel.uiState.collectAsStateWithLifecycle()
    val tab = ExploreTab.entries[pager.currentPage]
    val sources = remember(navigation, pager) {
        SourcesNavigation(navigation.onOpenSource, navigation.scrollToTop.whileShown(ExploreTab.Sources, pager)) {
            navigation.onLanguages(true)
        }
    }

    val extensionsNavigation = remember(navigation, pager) {
        ExtensionsNavigation(navigation.onOpenSite, navigation.onExtensionDetails, navigation.onRepositories,
            navigation.scrollToTop.whileShown(ExploreTab.Extensions, pager))
    }

    val migrate = remember(navigation, pager) {
        MigrateSourcesNavigation(navigation.onMigrateSource,
            navigation.scrollToTop.whileShown(ExploreTab.Migrate, pager))
    }

    val extensionsShown by rememberUpdatedState(navigation.onExtensions)

    LaunchedEffect(navigation.extensions) {
        if (navigation.extensions) {
            pager.scrollToPage(ExploreTab.Extensions.ordinal)
            extensionsShown()
        }
    }

    NrToast(extensions.notices) { id ->
        extensionsModel.onAction(ExtensionsAction.NoticeShown(id))
    }

    Scaffold(modifier, bars = ScaffoldBars(topBar = {
        Column {
            val searchable = tab == ExploreTab.Extensions

            SearchToolbar(extensions.searchQuery.takeIf { searchable },
                { extensionsModel.onAction(ExtensionsAction.Search(it)) },
                options = SearchToolbarOptions(
                    titleContent = { AppBarTitle(stringResource(R.string.common_explore_title)) },
                    searchEnabled = searchable, windowInsets = NoInsets,
                    actions = {
                        ExploreActions(tab, navigation)
                        NotificationBell(navigation.bell)
                    },
                ))

            val tabs = ExploreTab.entries.map { page ->
                val count = extensions.updates.takeIf { page == ExploreTab.Extensions && it > 0 }

                CountedTab(stringResource(page.label), count)
            }

            NrPagerTabRow(NrPagerTabs(tabs, pager, pinned = true))
        }
    }), options = ScaffoldOptions(contentWindowInsets = NoInsets)) { padding ->
        HorizontalPager(pager, Modifier.fillMaxSize().padding(padding), beyondViewportPageCount = 1,
            verticalAlignment = Alignment.Top, key = { ExploreTab.entries[it].name },
        ) { page ->
            when (ExploreTab.entries[page]) {
                ExploreTab.Sources -> SourcesPanel(sources)
                ExploreTab.Extensions -> ExtensionsList(extensions, extensionsNavigation, extensionsModel::onAction)
                ExploreTab.Migrate -> MigrateSourcesPanel(migrate)
            }
        }
    }
}

/**
 * Mihon's actions of each tab: the global search and the filter of the sources, the filter and the repositories of the
 * extensions; the Migrate tab has none, its guide being Mihon's own site.
 */
@Composable
private fun RowScope.ExploreActions(tab: ExploreTab, navigation: ExploreNavigation) {
    when (tab) {
        ExploreTab.Sources -> {
            NrIconButton(NrIconButtonSpec(stringResource(R.string.explore_global_search_description),
                Icons.Outlined.TravelExplore), navigation.onGlobalSearch)

            NrIconButton(NrIconButtonSpec(stringResource(R.string.common_filter_label), Icons.Outlined.FilterList),
                { navigation.onLanguages(true) })
        }
        ExploreTab.Extensions -> {
            NrIconButton(NrIconButtonSpec(stringResource(R.string.common_filter_label), Icons.Outlined.FilterList),
                { navigation.onLanguages(false) })

            NrMenuButton(listOf(NrMenuItemSpec(stringResource(R.string.explore_repositories_title),
                navigation.onRepositories)))
        }
        ExploreTab.Migrate -> Unit
    }
}

/** The shell's request to bring a list to its top, kept for [tab] while it is the page shown. */
private fun Flow<Unit>.whileShown(tab: ExploreTab, pager: PagerState): Flow<Unit> =
    filter { pager.currentPage == tab.ordinal }
