// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, MangaScreen of app/src/main/java/eu/kanade/presentation/manga/MangaScreen.kt.
// Modified for Novel Realm: the kit's scaffold, the resume bar of the novel page of main in place of the floating
// button, and the opening traced from the tap to the frame that draws the rows; no download from the bars while the
// novel's source is missing, as Mihon's stub source.
package com.novelrealm.mobile.feature.novel.page

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.LifecycleStartEffect
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.designsystem.motion.rememberReducedMotion
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.refresh.PullRefresh
import com.novelrealm.mobile.core.designsystem.refresh.PullRefreshSpec
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.spacing.isTabletLayout
import com.novelrealm.mobile.core.ui.navigation.MoveWhenResumed
import com.novelrealm.mobile.core.ui.opening.Opening
import com.novelrealm.mobile.core.ui.opening.ReportOpened
import com.novelrealm.mobile.core.ui.selection.ChapterCommands
import com.novelrealm.mobile.core.ui.selection.ChapterSelection
import com.novelrealm.mobile.core.ui.selection.ChapterSelectionBar
import com.novelrealm.mobile.core.ui.selection.SelectedChapter
import com.novelrealm.mobile.feature.novel.bars.NovelBarFacts
import com.novelrealm.mobile.feature.novel.bars.NovelTopBar
import com.novelrealm.mobile.feature.novel.bars.ResumeActions
import com.novelrealm.mobile.feature.novel.bars.ResumeBar
import com.novelrealm.mobile.feature.novel.bars.ResumeTarget
import com.novelrealm.mobile.feature.novel.chapters.ChapterListItem
import com.novelrealm.mobile.feature.novel.overview.NovelAction
import kotlinx.coroutines.launch

private const val CHAPTER_PANE_SHARE = 0.5f

/** Mihon's page of a novel: its bar, its header and chapters under pull-to-refresh, the resume and selection bars. */
@Composable
internal fun NovelPage(page: NovelPageInput, modifier: Modifier = Modifier) {
    val state = page.state
    val list = rememberLazyListState()
    val twoPanes = isTabletLayout()
    val barInset = remember { mutableIntStateOf(0) }
    val actions = rememberNovelPageActions(page)

    BackHandler(enabled = state.selection.isNotEmpty()) { page.onAction(NovelAction.SelectAll(false)) }
    ReportOpened(Opening.Novel, ready = state.listLoaded)
    MoveWhenResumed(state.reviews.open != null) { state.reviews.open?.let(page.navigation.onReviews) }
    LifecycleStartEffect(Unit) { onStopOrDispose { page.onAction(NovelAction.Left) } }

    val novel = state.novel ?: return Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
    val downloadable = state.site?.stub != true
    val bars = ScaffoldBars(
        topBar = {
            NovelTopBar(NovelBarFacts(novel, state.site?.webUrl, state.list.filtered, state.selection.size,
                list.takeUnless { twoPanes }, downloadable), actions.bar, actions.selection) { amount, custom ->
                page.onAction(NovelAction.DownloadNext(amount, custom))
            }
        },
        bottomBar = { NovelBottomBar(page, list, { barInset.intValue }, twoPanes) },
        snackbarHost = {
            NrSnackbarHost(NrNoticeQueue(state.notices) { id, result ->
                page.onAction(NovelAction.NoticeDone(id, result))
            })
        })

    Scaffold(modifier, bars = bars) { padding ->
        val inset = with(LocalDensity.current) { padding.calculateTopPadding().roundToPx() }

        SideEffect { barInset.intValue = inset }
        PullRefresh(PullRefreshSpec(state.refresh.turning, state.selection.isEmpty() && state.site != null,
            { page.onAction(NovelAction.Refresh) }, PaddingValues(top = padding.calculateTopPadding()))) {
            NovelPageBody(NovelBody(state, list, padding, actions.header, actions.rows), twoPanes)
        }
    }
}

/** The selection's commands while chapters are selected, Mihon's start or resume button otherwise. */
@Composable
private fun NovelBottomBar(page: NovelPageInput, list: LazyListState, barInset: () -> Int, twoPanes: Boolean) {
    val state = page.state
    val selection = remember(state.list, state.selection) {
        ChapterSelection(state.list.chapters.filter { it.id in state.selection }.map {
            val download = state.list.downloadStates[it.id]

            SelectedChapter(it.id, it.bookmark, it.read, started = it.position != ChapterPosition.START,
                downloaded = download == Download.State.DOWNLOADED, failed = download == Download.State.ERROR)
        })
    }

    val next = state.list.next
    val placement = if (twoPanes) {
        Modifier.fillMaxWidth().wrapContentWidth(Alignment.End).fillMaxWidth(CHAPTER_PANE_SHARE)
    } else {
        Modifier
    }

    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        if (next != null && selection.ids.isEmpty()) {
            ResumeBar(ResumeTarget(next, state.list.started), ResumeActions({ page.navigation.onOpenChapter(next.id) },
                rememberLocator(page, list, barInset)), placement)
        }

        ChapterSelectionBar(selection, ChapterCommands(
            onBookmark = { page.onAction(NovelAction.BookmarkSelected(it)) },
            onMarkRead = { page.onAction(NovelAction.MarkSelectedRead(it)) },
            onMarkPreviousRead = { page.onAction(NovelAction.MarkPreviousRead) },
            onDownload = { page.onAction(NovelAction.DownloadSelected) }.takeIf { state.site?.stub != true },
            onDelete = { page.onAction(NovelAction.DeleteSelected(it.toSet())) }))
    }
}

/** Scrolls the list to the next chapter, null when the filters hide it. */
@Composable
private fun rememberLocator(page: NovelPageInput, list: LazyListState, barInset: () -> Int): (() -> Unit)? {
    val scope = rememberCoroutineScope()
    val glide = !rememberReducedMotion()
    val items = page.state.list.items
    val next = page.state.list.next ?: return null
    val index = items.indexOfFirst { it is ChapterListItem.Item && it.chapter.id == next.id }.takeIf { it >= 0 }

    return index?.let { { scope.launch { list.locateChapter(it, items.size, barInset(), glide) } } }
}

/** The actions of the page, built once: rows that took new lambdas at each emission would all compose again. */
@Composable
private fun rememberNovelPageActions(page: NovelPageInput): NovelPageActions {
    val latest by rememberUpdatedState(page)

    return remember { novelPageActions { latest } }
}
