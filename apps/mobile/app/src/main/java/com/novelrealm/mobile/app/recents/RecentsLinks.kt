package com.novelrealm.mobile.app.recents

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.novelrealm.mobile.core.ui.notification.NotificationBellSpec
import com.novelrealm.mobile.core.ui.selection.TabSelection
import com.novelrealm.mobile.feature.download.queue.DownloadQueueRoute
import com.novelrealm.mobile.feature.explore.migratedialog.MigrateDialogRoute
import com.novelrealm.mobile.feature.history.overview.HistoryNavigation
import com.novelrealm.mobile.feature.history.overview.HistoryScreen
import com.novelrealm.mobile.feature.library.category.CategoryRoute
import com.novelrealm.mobile.feature.novel.overview.NovelRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute
import com.novelrealm.mobile.feature.updates.overview.UpdatesNavigation
import com.novelrealm.mobile.feature.updates.overview.UpdatesScreen

/** What the shell hands the pages of « Récents »: where a route opens, the link of a selection to its bar, the bell. */
internal data class RecentsLinks(
    val open: (Any) -> Unit,
    val selection: TabSelection = TabSelection(),
    val bell: () -> NotificationBellSpec? = { null },
)

/** The page [tab] of « Récents »: Updates or History, each opening a chapter in the reader and a novel on its page. */
@Composable
internal fun RecentsPageContent(tab: RecentsTab, page: RecentsPage, links: RecentsLinks) {
    val reselect by rememberUpdatedState(links.reselect(tab))

    LaunchedEffect(page.reselect) { page.reselect.collect { reselect?.invoke() } }

    when (tab) {
        RecentsTab.Updates -> UpdatesScreen(remember(links, page) { links.updates(page) })
        RecentsTab.History -> HistoryScreen(remember(links, page) { links.history(page) })
    }
}

/**
 * What a new tap on the tab does on the page [tab], beside what the page does itself: Mihon's Updates tab opens the
 * download queue, and History, which resumes the next chapter to read with its own view model, needs nothing more.
 */
internal fun RecentsLinks.reselect(tab: RecentsTab): (() -> Unit)? =
    if (tab == RecentsTab.Updates) ({ open(DownloadQueueRoute) }) else null

internal fun RecentsLinks.updates(page: RecentsPage) = UpdatesNavigation(
    onOpenNovel = { open(NovelRoute(it, fromSource = false)) },
    onOpenChapter = { open(ReaderRoute(it)) },
    selection = selection,
    onBar = page.onBar,
    shown = page.shown,
)

internal fun RecentsLinks.history(page: RecentsPage) = HistoryNavigation(
    onOpenNovel = { open(NovelRoute(it, fromSource = false)) },
    onOpenChapter = { open(ReaderRoute(it)) },
    onOpenCategories = { open(CategoryRoute) },
    onMigrate = { from, to -> open(MigrateDialogRoute(from, to)) },
    reselect = page.reselect,
    onBar = page.onBar,
    bell = bell,
)
