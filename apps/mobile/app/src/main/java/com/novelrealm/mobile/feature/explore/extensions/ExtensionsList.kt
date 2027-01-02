// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/browse/extension/ExtensionsTab.kt
// and app/src/main/java/eu/kanade/presentation/browse/ExtensionsScreen.kt (ExtensionsScreen, ExtensionContent).
// Modified for Novel Realm: the pull of the kit refreshes the index of the sites and the repositories together.
package com.novelrealm.mobile.feature.explore.extensions

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.source.extensions.ExtensionItem
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreenCommand
import com.novelrealm.mobile.core.designsystem.placeholder.LoadingScreen
import com.novelrealm.mobile.core.designsystem.refresh.PullRefresh
import com.novelrealm.mobile.core.designsystem.refresh.PullRefreshSpec
import com.novelrealm.mobile.core.designsystem.scroll.VerticalFastScroller
import com.novelrealm.mobile.feature.explore.languages.sourceLanguageName
import kotlinx.coroutines.flow.Flow

@Composable
internal fun ExtensionsList(state: ExtensionsUiState, navigation: ExtensionsNavigation,
    onAction: (ExtensionsAction) -> Unit, modifier: Modifier = Modifier) {
    PullRefresh(PullRefreshSpec(state.isRefreshing, enabled = !state.isLoading,
        onRefresh = { onAction(ExtensionsAction.Refresh) }), modifier) {
        when {
            state.isLoading -> LoadingScreen()
            state.isEmpty -> EmptyScreen(stringResource(
                if (state.searchQuery.isNullOrBlank()) R.string.explore_extensions_empty
                else R.string.common_no_results_empty), actions = listOf(EmptyScreenCommand(
                    stringResource(R.string.explore_repositories_title), Icons.Rounded.Settings,
                    navigation.onOpenRepositories)))
            else -> ExtensionRows(state.items, navigation, onAction)
        }
    }
}

@Composable
private fun ExtensionRows(items: List<ExtensionListItem>, navigation: ExtensionsNavigation,
    onAction: (ExtensionsAction) -> Unit) {
    val list = rememberLazyListState()

    LaunchedEffect(navigation.scrollToTop, list) { navigation.scrollToTop.collect { list.scrollToItem(0) } }

    VerticalFastScroller(list, Modifier.fillMaxSize()) {
        LazyColumn(state = list) {
            items(items, key = { it.key() }, contentType = { it::class }) { item ->
                ExtensionListRow(item, navigation, onAction, Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun ExtensionListRow(item: ExtensionListItem, navigation: ExtensionsNavigation,
    onAction: (ExtensionsAction) -> Unit, modifier: Modifier = Modifier) {
    when (item) {
        ExtensionListItem.UpdatesHeader ->
            ExtensionHeader(stringResource(R.string.explore_extensions_updates_header), modifier) {
                NrButton(NrButtonSpec(stringResource(R.string.explore_extension_update_all_label)),
                    { onAction(ExtensionsAction.UpdateAll) })
            }
        ExtensionListItem.AddedHeader ->
            ExtensionHeader(stringResource(R.string.explore_extensions_added_header), modifier)
        is ExtensionListItem.LanguageHeader -> ExtensionHeader(sourceLanguageName(item.language), modifier)
        is ExtensionListItem.Item -> ExtensionRow(item, ExtensionRowActions(
            add = { onAction(ExtensionsAction.Add(item.extension.key)) },
            cancel = { onAction(ExtensionsAction.Cancel(item.extension.key)) },
            openDetails = { navigation.onOpenDetails(item.extension.key) },
            openSite = { url -> navigation.onOpenSite(url, item.extension) },
            remove = { onAction(ExtensionsAction.Remove(item.extension.key)) },
        ), modifier)
    }
}

private fun ExtensionListItem.key(): String = when (this) {
    ExtensionListItem.UpdatesHeader -> "updates"
    ExtensionListItem.AddedHeader -> "added"
    is ExtensionListItem.LanguageHeader -> "language-$language"
    is ExtensionListItem.Item -> "extension-${extension.key}"
}

/** What the Extensions tab opens: a site in the WebView, the details of an added extension, and the repositories. */
data class ExtensionsNavigation(
    val onOpenSite: (url: String, extension: ExtensionItem) -> Unit,
    val onOpenDetails: (key: String) -> Unit,
    val onOpenRepositories: () -> Unit,
    val scrollToTop: Flow<Unit>,
)
