// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/library/LibraryTab.kt.
// Modified for Novel Realm to bind the library route to the shell and open the download queue from the toolbar.
package com.novelrealm.mobile.feature.library.overview

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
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
import com.novelrealm.mobile.core.data.library.favorite.toOption
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.core.designsystem.placeholder.LoadingScreen
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldOptions
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.noticequeue.RefreshNoticeEffect
import com.novelrealm.mobile.core.ui.category.ChangeCategoryActions
import com.novelrealm.mobile.core.ui.category.ChangeCategoryDialog
import com.novelrealm.mobile.core.ui.category.RemoveNovelActions
import com.novelrealm.mobile.core.ui.category.RemoveNovelDialog
import com.novelrealm.mobile.core.ui.category.RemoveNovelPrompt
import com.novelrealm.mobile.core.ui.selection.TabSelectionEffect
import com.novelrealm.mobile.core.ui.startup.ReportStartDrawn
import com.novelrealm.mobile.feature.library.grid.LibraryPageEvent
import com.novelrealm.mobile.feature.library.header.LibraryHeader
import com.novelrealm.mobile.feature.library.header.LibraryHeaderActions
import com.novelrealm.mobile.feature.library.header.LibraryHeaderContent
import com.novelrealm.mobile.feature.library.header.LibrarySelectionActions
import com.novelrealm.mobile.feature.library.notice.LibraryNotice
import com.novelrealm.mobile.feature.library.selection.LibrarySelectionBar
import com.novelrealm.mobile.feature.library.selection.LibrarySelectionCommands
import com.novelrealm.mobile.feature.library.settings.LibrarySettingsPanel

@Composable
fun LibraryScreen(navigation: LibraryNavigation, modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val onAction: (LibraryAction) -> Unit = remember(viewModel) { viewModel::onAction }
    val routes by rememberUpdatedState(navigation)

    RefreshNoticeEffect(state.refresh) { viewModel.onAction(LibraryAction.RefreshShown(it)) }
    TabSelectionEffect(navigation.selection, { state.selectionMode }) { onAction(LibraryAction.ClearSelection) }
    // Lets the start be measured up to the library's covers, not its loading screen
    ReportStartDrawn(ready = !state.isLoading)

    LaunchedEffect(navigation.reselect) { navigation.reselect.collect { onAction(LibraryAction.ShowSettings) } }
    SideEffect(state.chapterToOpen) {
        state.chapterToOpen?.let { chapterId ->
            onAction(LibraryAction.ChapterOpened)
            routes.onOpenChapter(chapterId)
        }
    }

    BackHandler(enabled = state.selectionMode || state.searchQuery != null) {
        if (state.selectionMode) onAction(LibraryAction.ClearSelection) else onAction(LibraryAction.Search(null))
    }

    LibraryFrame(state, navigation, onAction, modifier)
    LibraryDialogs(state, navigation, onAction)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryFrame(state: LibraryUiState, navigation: LibraryNavigation, onAction: (LibraryAction) -> Unit,
    modifier: Modifier = Modifier) {
    val haptics = rememberNrHaptics()
    val onPage: (LibraryPageEvent) -> Unit = { event ->
        when (event) {
            is LibraryPageEvent.Press -> if (state.selectionMode) {
                onAction(LibraryAction.ToggleSelection(event.category.id, event.novelId))
            } else {
                navigation.onOpenNovel(event.novelId)
            }
            is LibraryPageEvent.Hold -> {
                onAction(LibraryAction.ToggleRangeSelection(event.category.id, event.novelId))
                haptics.longPress()
            }
            is LibraryPageEvent.Resume -> onAction(LibraryAction.ContinueReading(event.novelId))
            LibraryPageEvent.GlobalSearch -> navigation.onGlobalSearch(state.searchQuery.orEmpty())
        }
    }

    Scaffold(modifier, bars = ScaffoldBars(
        topBar = { scroll ->
            LibraryHeader(headerContent(state), headerActions(state, navigation, onAction),
                scroll.takeUnless { state.display.showCategoryTabs })
        },
        bottomBar = { LibrarySelectionBar(state.selectionMode, selectionCommands(state, navigation, onAction)) },
        snackbarHost = { NrSnackbarHost(noticeQueue(state, onAction)) },
    ), options = ScaffoldOptions(contentWindowInsets = WindowInsets(0))) { padding ->
        when {
            state.isLoading -> LoadingScreen(Modifier.padding(padding))
            state.searchQuery.isNullOrEmpty() && !state.hasActiveFilters && state.isLibraryEmpty ->
                EmptyScreen(stringResource(R.string.library_empty), Modifier.padding(padding))
            else -> LibraryContent(state, LibraryContentEvents(onPage, { onAction(LibraryAction.ChangePage(it)) },
                { category -> onAction(LibraryAction.Refresh(category?.id, fromPull = true)) }), padding)
        }
    }
}

@Composable
private fun LibraryDialogs(state: LibraryUiState, navigation: LibraryNavigation, onAction: (LibraryAction) -> Unit) {
    val close = { onAction(LibraryAction.CloseDialog) }

    when (val dialog = state.dialog) {
        LibraryDialog.SettingsSheet -> LibrarySettingsPanel(state.activeCategory, close)
        is LibraryDialog.Remove -> RemoveNovelDialog(
            RemoveNovelPrompt(dialog.items.size, dialog.hasDownloads, allowFilesOnly = true),
            RemoveNovelActions(close) { library, files -> onAction(LibraryAction.ConfirmRemoval(library, files)) })
        is LibraryDialog.ChangeCategory -> ChangeCategoryDialog(dialog.initialSelection.map { it.toOption() },
            ChangeCategoryActions(close, {
                onAction(LibraryAction.ClearSelection)
                navigation.onEditCategories()
            }) { include, exclude -> onAction(LibraryAction.SetCategories(dialog.novelIds, include, exclude)) })
        null -> Unit
    }
}

@Composable
private fun headerContent(state: LibraryUiState): LibraryHeaderContent {
    val title = state.toolbarTitle(state.coercedActiveCategoryIndex)
    val name = when {
        title.category == null -> stringResource(R.string.common_library_title)
        title.category.isSystemCategory -> stringResource(R.string.library_default_shelf_label)
        else -> title.category.name
    }

    return LibraryHeaderContent(name, title.count, state.searchQuery, state.hasActiveFilters, state.selection.size)
}

private fun headerActions(state: LibraryUiState, navigation: LibraryNavigation, onAction: (LibraryAction) -> Unit) =
    LibraryHeaderActions(
        search = { onAction(LibraryAction.Search(it)) },
        filter = { onAction(LibraryAction.ShowSettings) },
        openRandom = {
            val item = state.getItemsForCategoryId(state.activeCategory?.id).randomOrNull()

            if (item != null) navigation.onOpenNovel(item.id) else onAction(LibraryAction.NothingToPick)
        },
        editCategories = navigation.onEditCategories,
        openDownloadQueue = navigation.onOpenDownloadQueue,
        selection = LibrarySelectionActions({ onAction(LibraryAction.ClearSelection) },
            { onAction(LibraryAction.SelectAll) }, { onAction(LibraryAction.InvertSelection) }),
        updateLibrary = { onAction(LibraryAction.Refresh(null, fromPull = false)) },
        updateCategory = { onAction(LibraryAction.Refresh(state.activeCategory?.id, fromPull = false)) },
        bell = navigation.bell,
    )

private fun selectionCommands(state: LibraryUiState, navigation: LibraryNavigation,
    onAction: (LibraryAction) -> Unit) = LibrarySelectionCommands(
    changeCategories = { onAction(LibraryAction.OpenChangeCategory) },
    markRead = { onAction(LibraryAction.MarkRead(it)) },
    download = { onAction(LibraryAction.DownloadSelection(it)) },
    migrate = {
        val ids = state.selection.toList()

        onAction(LibraryAction.ClearSelection)
        navigation.onMigrate(ids)
    },
    remove = { onAction(LibraryAction.RemoveSelection) },
)

private fun noticeQueue(state: LibraryUiState, onAction: (LibraryAction) -> Unit) = NrNoticeQueue(
    state.notices.map { notice ->
        when (notice) {
            is LibraryNotice.NoNextChapter -> NrNotice(notice.id,
                UiText.Resource(R.string.library_no_next_chapter_message))
            is LibraryNotice.NoNovels -> NrNotice(notice.id, UiText.Resource(R.string.library_random_empty_message))
        }
    } + listOfNotNull(state.refresh.notice),
) { id, _ ->
    if (id == state.refresh.notice?.id) onAction(LibraryAction.RefreshShown(id))
    else onAction(LibraryAction.NoticeEnded(id))
}
