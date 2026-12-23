package com.novelrealm.mobile.app.recents

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.core.designsystem.pager.NrPageBar
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldOptions
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter

/**
 * « Récents » gathers « Nouveautés » and « Historique » under one tab, as TachiyomiJ2K's Recents does, and opens on
 * « Nouveautés ».
 * A swipe or a tab moves between them under one bar that stays still, as Mihon's library moves between categories;
 * each page hands that bar its actions and its mode. The page shown is drawn first, the other one just after, then
 * both stay composed, so each keeps its data, scroll, selection and search, and neither loads again when it comes back
 * into view. [content] draws each page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecentsScreen(navigation: RecentsNavigation, modifier: Modifier = Modifier,
    content: @Composable (RecentsTab, RecentsPage) -> Unit) {
    val pager = rememberPagerState { RecentsTab.entries.size }
    val bars = remember { mutableStateMapOf<RecentsTab, NrPageBar>() }
    val mode = bars[RecentsTab.entries[pager.currentPage]]?.mode
    val shown by rememberUpdatedState(navigation.onNewChapters)
    val pages = remember(navigation.reselect, pager) {
        RecentsTab.entries.associateWith { tab ->
            RecentsPage(navigation.reselect.whileShown(tab) { pager.currentPage }, { bars[tab] = it },
                { pager.settledPage == tab.ordinal })
        }
    }

    LaunchedEffect(navigation.newChapters) {
        if (navigation.newChapters) {
            pager.scrollToPage(RecentsTab.Updates.ordinal)
            shown()
        }
    }

    Scaffold(modifier, bars = ScaffoldBars(topBar = { RecentsBar(RecentsBarSpec(pager, bars, mode, navigation.bell)) }),
        options = ScaffoldOptions(contentWindowInsets = NoInsets)) { padding ->
        RecentsPages(pager, mode == null, Modifier.padding(padding)) { tab -> content(tab, pages.getValue(tab)) }
    }
}

/** The shell's request of a new tap on the tab, kept for [tab] while it is the page [shown]. */
internal fun Flow<Unit>.whileShown(tab: RecentsTab, shown: () -> Int): Flow<Unit> = filter { shown() == tab.ordinal }

/**
 * The pager stays still while a page holds a mode. The page beside the shown one is composed once the tab opened, as
 * Mihon's tabs compose only the page shown, then stays composed, so a swipe slides a list already laid out, and its
 * screen does not load again.
 */
@Composable
private fun RecentsPages(pager: PagerState, swipeable: Boolean, modifier: Modifier = Modifier,
    page: @Composable (RecentsTab) -> Unit) {
    var beside by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        delay(Duration.enter.milliseconds)
        beside = RecentsTab.entries.lastIndex
    }

    HorizontalPager(pager, modifier.fillMaxSize(), beyondViewportPageCount = beside,
        verticalAlignment = Alignment.Top, userScrollEnabled = swipeable,
        key = { RecentsTab.entries[it].name }) { index ->
        page(RecentsTab.entries[index])
    }
}
