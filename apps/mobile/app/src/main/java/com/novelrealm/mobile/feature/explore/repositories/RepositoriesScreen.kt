// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 762f71d, app/src/main/java/eu/kanade/presentation/more/settings/screen/browse/
// ExtensionStoresScreen.kt and components/ExtensionStoresScreen.kt.
// Modified for Novel Realm: the screen of a route with its way back; the refresh turns while the repositories answer.
package com.novelrealm.mobile.feature.explore.repositories

import android.content.ClipData
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.extension.repos.ExtensionRepository
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.button.FloatingButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.button.ScrollFloatingActionButton
import com.novelrealm.mobile.core.designsystem.notice.NrToast
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.core.designsystem.placeholder.LoadingScreen
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.ui.opening.openInBrowser
import com.novelrealm.mobile.feature.explore.repositoryedit.RepositoryAddDialog
import com.novelrealm.mobile.feature.explore.repositoryedit.RepositoryCard
import com.novelrealm.mobile.feature.explore.repositoryedit.RepositoryCardActions
import com.novelrealm.mobile.feature.explore.repositoryedit.RepositoryEntry
import com.novelrealm.mobile.feature.explore.repositoryedit.RepositoryRemoveDialog
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepositoriesScreen(navigation: RepositoriesNavigation, modifier: Modifier = Modifier,
    viewModel: RepositoriesViewModel = viewModel(factory = RepositoriesViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val offered by navigation.offered.collectAsStateWithLifecycle()
    val onAction = viewModel::onAction
    val list = rememberLazyListState()

    SideEffect(offered) {
        offered?.let { link ->
            navigation.heard()
            onAction(RepositoriesAction.ShowDialog(RepositoryDialog.Add(link)))
        }
    }

    NrToast(state.notices) { id -> onAction(RepositoriesAction.NoticeShown(id)) }

    Scaffold(modifier, bars = ScaffoldBars(
        topBar = { scroll ->
            AppBar(stringResource(R.string.explore_repositories_title), options = AppBarOptions(
                navigateUp = navigation.onBack, scrollBehavior = scroll,
                actions = { RefreshButton(state.isRefreshing) { onAction(RepositoriesAction.Refresh) } }))
        },
        floatingActionButton = {
            ScrollFloatingActionButton(FloatingButtonSpec(stringResource(R.string.explore_extension_add_label),
                Icons.Rounded.Add) { onAction(RepositoriesAction.ShowDialog(RepositoryDialog.Add())) }, list)
        },
    )) { padding ->
        when {
            state.isLoading -> LoadingScreen(Modifier.padding(padding))
            state.isEmpty ->
                EmptyScreen(stringResource(R.string.explore_repositories_empty), Modifier.padding(padding))
            else -> RepositoryList(state.repositories, list, padding, onAction)
        }
    }

    RepositoryDialogs(state, onAction)
}

@Composable
private fun RefreshButton(refreshing: Boolean, onRefresh: () -> Unit) {
    val status = if (refreshing) NrButtonStatus.Loading else NrButtonStatus.Ready

    NrIconButton(NrIconButtonSpec(stringResource(R.string.kit_page_refresh_label), Icons.Rounded.Refresh,
        state = status), onRefresh)
}

@Composable
private fun RepositoryList(repositories: List<ExtensionRepository>, list: LazyListState, padding: PaddingValues,
    onAction: (RepositoriesAction) -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    LazyColumn(Modifier.fillMaxSize(), list, contentPadding = padding + PaddingValues(NrSpace.lg),
        verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        items(repositories, key = { it.key }) { repository ->
            RepositoryCard(repository.title, repository.link, RepositoryCardActions(
                openPage = { context.openInBrowser(repository.page) },
                copyLink = {
                    val link = ClipData.newPlainText(repository.title, repository.link)

                    scope.launch { clipboard.setClipEntry(link.toClipEntry()) }
                },
                remove = { onAction(RepositoriesAction.ShowDialog(RepositoryDialog.Remove(repository))) },
            ), Modifier.animateItem())
        }
    }
}

@Composable
private fun RepositoryDialogs(state: RepositoriesUiState, onAction: (RepositoriesAction) -> Unit) {
    val dismiss = { onAction(RepositoriesAction.DismissDialog) }

    when (val dialog = state.dialog) {
        null -> Unit
        is RepositoryDialog.Add -> RepositoryAddDialog(RepositoryEntry(state.repositories.map { it.link },
            dialog.offered, dialog.adding, dialog.refused), dismiss) { onAction(RepositoriesAction.Add(it)) }
        is RepositoryDialog.Remove -> dialog.repository.run {
            RepositoryRemoveDialog(title, link, dismiss) { onAction(RepositoriesAction.Remove(key)) }
        }
    }
}
