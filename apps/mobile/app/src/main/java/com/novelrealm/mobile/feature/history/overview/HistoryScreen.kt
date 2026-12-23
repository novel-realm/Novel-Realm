// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/history/HistoryScreen.kt and
// app/src/main/java/eu/kanade/tachiyomi/ui/history/HistoryTab.kt.
// Modified for Novel Realm: the search and the clearing in the bar « Récents » shares with Updates, as main's History
// placed them; the chapter opened from the state.
package com.novelrealm.mobile.feature.history.overview

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.pager.NrPageBar
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.core.designsystem.placeholder.LoadingScreen
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldOptions
import com.novelrealm.mobile.core.ui.notification.NotificationBell
import com.novelrealm.mobile.core.ui.notification.NotificationBellSpec
import com.novelrealm.mobile.feature.history.rows.HistoryList
import com.novelrealm.mobile.feature.history.rows.HistoryRowTap

private val NoInsets = WindowInsets(0, 0, 0, 0)

@Composable
fun HistoryScreen(
    navigation: HistoryNavigation,
    modifier: Modifier = Modifier,
    viewModel: HistoryViewModel = viewModel(factory = HistoryViewModel.Factory),
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val openChapter by rememberUpdatedState(navigation.onOpenChapter)

    SideEffect(ui.openChapterId) {
        ui.openChapterId?.let { chapterId ->
            openChapter(chapterId)
            viewModel.onAction(HistoryAction.Opened)
        }
    }

    LaunchedEffect(viewModel, navigation.reselect) {
        navigation.reselect.collect { viewModel.onAction(HistoryAction.ResumeLast) }
    }

    HistoryContent(ui, { action ->
        when (action) {
            is HistoryAction.OpenNovel -> navigation.onOpenNovel(action.novelId)
            else -> viewModel.onAction(action)
        }
    }, modifier, HistoryChrome(navigation.onBar, navigation.bell, navigation.onOpenCategories, navigation.onMigrate))
}

/**
 * Where its part of the shared bar goes, the shell's bell, the screen of the categories, and the migration of a
 * duplicate.
 */
internal data class HistoryChrome(
    val onBar: (NrPageBar) -> Unit = {},
    val bell: () -> NotificationBellSpec? = { null },
    val onOpenCategories: () -> Unit = {},
    val onMigrate: (fromNovelId: Long, toNovelId: Long) -> Unit = { _, _ -> },
)

@Composable
internal fun HistoryContent(ui: HistoryUiState, onAction: (HistoryAction) -> Unit, modifier: Modifier = Modifier,
    chrome: HistoryChrome = HistoryChrome()) {
    val list = rememberLazyListState()
    val dispatch by rememberUpdatedState(onAction)
    val query by rememberUpdatedState(ui.searchQuery)
    val labels = HistoryBarLabels(stringResource(R.string.common_search), stringResource(R.string.common_recents_title),
        stringResource(R.string.history_search_hint))
    val bar = remember(ui.searchQuery != null, labels, chrome.bell) {
        historyBar(HistoryBarControls({ query }, { dispatch(HistoryAction.Search(it)) }, chrome.bell, {
            dispatch(HistoryAction.ShowDialog(HistoryDialog.DeleteAll))
        }), labels)
    }

    LaunchedEffect(ui.searchQuery) { if (ui.searchQuery != null) list.scrollToItem(0) }
    SideEffect(bar, chrome.onBar) { chrome.onBar(bar) }

    Scaffold(modifier, bars = ScaffoldBars(snackbarHost = {
        NrSnackbarHost(NrNoticeQueue(ui.notices) { id, _ -> onAction(HistoryAction.NoticeShown(id)) })
    }), options = ScaffoldOptions(contentWindowInsets = NoInsets)) { padding ->
        HistoryBody(ui, list, onAction, Modifier.padding(padding))
    }

    HistoryDialogs(ui.dialog, onAction, chrome)
}

@Composable
private fun HistoryBody(ui: HistoryUiState, list: LazyListState, onAction: (HistoryAction) -> Unit,
    modifier: Modifier = Modifier) {
    val rows = ui.list

    when {
        rows == null -> LoadingScreen(modifier)
        rows.isEmpty() -> {
            val searching = !ui.searchQuery.isNullOrEmpty()

            EmptyScreen(stringResource(if (searching) R.string.common_no_results_empty else R.string.history_empty),
                modifier)
        }
        else -> HistoryList(rows, list, { onAction(it.toAction()) }, modifier)
    }
}

private fun HistoryRowTap.toAction(): HistoryAction = when (this) {
    is HistoryRowTap.Resume -> HistoryAction.Resume(history.novelId, history.chapterId)
    is HistoryRowTap.Cover -> HistoryAction.OpenNovel(novelId)
    is HistoryRowTap.Delete -> HistoryAction.ShowDialog(HistoryDialog.Delete(history))
    is HistoryRowTap.Favorite -> HistoryAction.ShowDialog(HistoryDialog.Favorite(novelId))
}

/**
 * History's part of the shared bar: search and clear history, or the open search. The bar reads the query when it
 * draws, so typing does not hand a new bar to the shell on every letter.
 */
@OptIn(ExperimentalMaterial3Api::class)
private fun historyBar(controls: HistoryBarControls, labels: HistoryBarLabels) = NrPageBar(
    actions = {
        NrIconButton(NrIconButtonSpec(labels.searchDescription, Icons.Rounded.Search), { controls.change("") })
        ClearHistoryButton(controls.clear)
    },
    mode = if (controls.query() == null) null else {
        {
            SearchToolbar(controls.query(), controls.change,
                options = SearchToolbarOptions(titleContent = { AppBarTitle(labels.recentTitle) },
                    placeholderText = labels.searchHint, windowInsets = NoInsets, actions = {
                        ClearHistoryButton(controls.clear)
                        NotificationBell(controls.bell)
                    }))
        }
    },
)

private data class HistoryBarControls(val query: () -> String?, val change: (String?) -> Unit,
    val bell: () -> NotificationBellSpec?, val clear: () -> Unit)

private data class HistoryBarLabels(val searchDescription: String, val recentTitle: String, val searchHint: String)

@Composable
private fun ClearHistoryButton(onClear: () -> Unit) {
    NrIconButton(NrIconButtonSpec(stringResource(R.string.history_clear_description), Icons.Outlined.DeleteSweep),
        onClear)
}
