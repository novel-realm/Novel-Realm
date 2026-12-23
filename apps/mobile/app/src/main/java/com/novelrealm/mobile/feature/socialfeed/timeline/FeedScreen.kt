package com.novelrealm.mobile.feature.socialfeed.timeline

import androidx.compose.runtime.key
import com.novelrealm.mobile.core.ui.activity.postVeil
import com.novelrealm.mobile.core.ui.report.toApiReason
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.hidingheader.NrHidingBarState
import com.novelrealm.mobile.core.designsystem.hidingheader.NrHidingHeaderState
import com.novelrealm.mobile.core.designsystem.hidingheader.nrHidingHeader
import com.novelrealm.mobile.core.designsystem.hidingheader.rememberNrHidingHeaderState
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.refresh.PullRefresh
import com.novelrealm.mobile.core.designsystem.refresh.PullRefreshSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.feature.socialfeed.chrome.Arrivals
import com.novelrealm.mobile.feature.socialfeed.chrome.ArrivalsPill
import com.novelrealm.mobile.feature.socialfeed.chrome.FeedHeader
import com.novelrealm.mobile.feature.socialfeed.chrome.FeedHeaderHeight
import com.novelrealm.mobile.feature.socialfeed.chrome.FeedHeaderSpec
import com.novelrealm.mobile.feature.socialfeed.chrome.PublishButton
import com.novelrealm.mobile.core.ui.block.BlockMemberDialog
import com.novelrealm.mobile.feature.socialfeed.menu.PostMenuEvents
import com.novelrealm.mobile.feature.socialfeed.menu.PostMenuSheet
import com.novelrealm.mobile.core.designsystem.report.NrReportSheet
import com.novelrealm.mobile.feature.socialfeed.menu.rememberPostSharing
import com.novelrealm.mobile.feature.socialfeed.states.FeedElsewhere
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

private const val REFRESH_INTERVAL_MS = 30_000L

/** The tabs of the Fil, their view models and lists, in the order of [FeedScope], and the header over them. */
private class FeedTabs(val models: List<FeedViewModel>, val states: List<FeedUiState>, val lists: List<LazyListState>,
    val pager: PagerState, val header: NrHidingHeaderState)

/**
 * The Fil: « Abonnements » and « Communauté » as two pages a swipe turns, under a header that slides away with the
 * finger and never changes colour, and « Publier » in its fixed place. The Fil opens on the tab it last showed; the
 * first time, on « Abonnements » when someone followed has posted, else on « Communauté ».
 */
@Composable
fun FeedScreen(navigation: FeedNavigation, modifier: Modifier = Modifier,
    following: FeedViewModel = viewModel(key = FeedScope.Following.name,
        factory = FeedViewModel.factory(FeedScope.Following)),
    community: FeedViewModel = viewModel(key = FeedScope.Community.name,
        factory = FeedViewModel.factory(FeedScope.Community))) {
    val models = listOf(following, community)
    val states = models.map { it.uiState.collectAsStateWithLifecycle().value }
    val pager = rememberPagerState(states.first().remembered?.ordinal ?: 0) { FeedScope.entries.size }
    val header = rememberNrHidingHeaderState(with(LocalDensity.current) { FeedHeaderHeight.toPx() })
    val tabs = FeedTabs(models, states, FeedScope.entries.map { rememberLazyListState() }, pager, header)
    val merge = rememberMerge(tabs)
    val topRequest = navigation.scrollToTop

    TabMemory(tabs)
    BarEffects(tabs, navigation.bottomBar)
    SideEffect { header.pinned = { tabs.lists[pager.currentPage].atTop(header.heightPx) } }
    LaunchedEffect(topRequest) { topRequest.collect { merge(pager.currentPage) } }

    FeedFrame(tabs, navigation, merge, modifier)
}

/**
 * The shell's bottom bar follows the header while the Fil shows, as X's leaves with the header of its timeline, and
 * both come back whenever the list shown is at its top, as when it can no longer scroll.
 */
@Composable
private fun BarEffects(tabs: FeedTabs, bottomBar: NrHidingBarState?) {
    val header = tabs.header
    val lists = tabs.lists
    val pager = tabs.pager

    DisposableEffect(bottomBar, header) {
        bottomBar?.follow(header)
        onDispose { bottomBar?.release(header) }
    }

    LaunchedEffect(header, pager) {
        snapshotFlow { lists[pager.currentPage].atTop(header.heightPx) }.collect { top -> if (top) header.show() }
    }
}

/** A list at its top, where the header covers nothing but the list's own room. */
private fun LazyListState.atTop(header: Float): Boolean =
    firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset < header

/**
 * The pending posts of a tab come in, its list goes to its top and the header shows: a tap on the pill, on the tab
 * shown or on the Fil's entry of the bottom bar.
 */
@Composable
private fun rememberMerge(tabs: FeedTabs): (Int) -> Unit {
    val scope = rememberCoroutineScope()

    return { page ->
        tabs.models[page].onAction(FeedAction.ShowArrivals)
        tabs.header.show()
        scope.launch {
            withFrameNanos { }
            tabs.lists[page].animateScrollToItem(0)
        }
    }
}

/** Opens the tab the Fil last showed, or the first time the one [firstScope] picks, and keeps the one shown. */
@Composable
private fun TabMemory(tabs: FeedTabs) {
    val following = tabs.states.first()
    val pager = tabs.pager

    LaunchedEffect(following.loaded) {
        if (following.remembered == null) firstScope(following)?.let { scope ->
            pager.scrollToPage(scope.ordinal)
            tabs.models.first().onAction(FeedAction.Shown(scope))
        }
    }

    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { page ->
            tabs.models[page].onAction(FeedAction.Shown(FeedScope.entries[page]))
        }
    }
}

@Composable
private fun FeedFrame(tabs: FeedTabs, navigation: FeedNavigation, merge: (Int) -> Unit,
    modifier: Modifier = Modifier) {
    val scopeLabels = listOf(stringResource(FeedScope.Following.label), stringResource(FeedScope.Community.label))
    val header = tabs.header
    val page = tabs.pager.currentPage
    val state = tabs.states[page]
    val model = tabs.models[page]
    val density = LocalDensity.current
    var notice by remember { mutableIntStateOf(0) }
    val rise by animateDpAsState(with(density) { if (notice > 0) notice.toDp() + NrSpace.sm else NrSpace.none },
        tween(Duration.normal), label = "publish rise")
    val shown = { with(density) { FeedHeaderHeight + header.offset.toDp() } }
    val list = tabs.lists[page]
    val pill = Modifier.offset {
        // Under the posts that wait on top of the list, whose failure and « Réessayer » it would cover.
        IntOffset(0, maxOf(shown().roundToPx(), list.outboxBottom()) + NrSpace.md.roundToPx())
    }

    val compose = remember(header, navigation.compose) {
        {
            header.show()
            navigation.compose()
        }
    }

    Box(modifier.fillMaxSize().clipToBounds().nrHidingHeader(header)) {
        // A pull starts at the top of a list, where the header always shows.
        PullRefresh(PullRefreshSpec(state.pulling, true, { model.onAction(FeedAction.Pull) },
            PaddingValues(top = FeedHeaderHeight))) {
            FeedPages(tabs, navigation)
        }

        FeedHeader(FeedHeaderSpec(scopeLabels, tabs.pager, navigation.readers, navigation.messages,
            navigation.unreadMessages, navigation.bell) { merge(page) },
            Modifier.offset { IntOffset(0, header.offset.roundToInt()) })
        val arrivals = state.pending.filterNot { it.deleted }.map { it.author }
        ArrivalsPill(Arrivals(state.pending.size, arrivals) { merge(page) },
            Modifier.align(Alignment.TopCenter).then(pill))
        PublishButton(compose,
            Modifier.align(Alignment.BottomEnd).padding(NrSpace.lg).offset { IntOffset(0, -rise.roundToPx()) })
        Box(Modifier.align(Alignment.BottomCenter).onSizeChanged { notice = it.height }) {
            // Each tab has its own snackbar, so that turning the page ends the notices of the tab left.
            key(page) {
                NrSnackbarHost(NrNoticeQueue(state.shownNotices) { id, result ->
                    model.onAction(FeedAction.Noticed(id, result))
                })
            }
        }
    }
}

@Composable
private fun FeedPages(tabs: FeedTabs, navigation: FeedNavigation) {
    var menu by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    val haptics = rememberNrHaptics()
    val scope = rememberCoroutineScope()
    val pager = tabs.pager
    // The pager, not the tabs built anew on every state, so that the hooks of the posts stay equal and they skip.
    val elsewhere = FeedElsewhere({ scope.launch { pager.animateScrollToPage(FeedScope.Community.ordinal) } },
        navigation.readers, navigation.member, navigation.message)
    val sharing = rememberPostSharing(navigation) { tabs.models[tabs.pager.currentPage].onAction(FeedAction.Say(it)) }
    val sheet = menu != null || tabs.states.any { it.reporting != null || it.blocking != null }

    SideEffect(sheet) { if (sheet) tabs.header.show() }

    HorizontalPager(tabs.pager, Modifier.fillMaxSize(), key = { FeedScope.entries[it].name }) { index ->
        val model = tabs.models[index]
        val hooks = FeedRowHooks(navigation, sharing, elsewhere, { post -> menu = index to post.id }, haptics)
        val top = with(LocalDensity.current) { tabs.header.heightPx.toDp() }

        RefreshEffect(model::onAction)
        FeedList(FeedPage(FeedScope.entries[index], tabs.states[index], tabs.lists[index], top), hooks,
            model::onAction)
    }

    menu?.let { (index, id) ->
        val model = tabs.models[index]
        val post = tabs.states[index].visible.firstOrNull { it.id == id && !it.deleted }

        SideEffect(post == null) { if (post == null) menu = null }

        if (post != null) PostMenuSheet(post, post.postVeil(id in tabs.states[index].revealed), PostMenuEvents(
            delete = { model.onAction(FeedAction.Delete(post)) }, hide = { model.onAction(FeedAction.Hide(post)) },
            mute = { model.onAction(FeedAction.Mute(post)) }, report = { model.onAction(FeedAction.AskReport(post)) },
            block = { model.onAction(FeedAction.AskBlock(post)) }, pin = { model.onAction(FeedAction.Pin(post)) },
            download = { sharing.save(post) },
        )) { menu = null }
    }

    tabs.models.forEachIndexed { index, model -> FeedSheets(tabs.states[index], model::onAction) }
}

@Composable
private fun RefreshEffect(send: (FeedAction) -> Unit) {
    val lifecycle = LocalLifecycleOwner.current

    LaunchedEffect(send, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            send(FeedAction.Refresh)

            while (true) {
                delay(REFRESH_INTERVAL_MS)
                send(FeedAction.Poll)
            }
        }
    }
}

@Composable
private fun FeedSheets(state: FeedUiState, send: (FeedAction) -> Unit) {
    if (state.reporting != null) NrReportSheet({ send(FeedAction.AskReport(null)) }) {
        send(FeedAction.Report(it.toApiReason()))
    }

    state.blocking?.let { prompt ->
        BlockMemberDialog(prompt, { send(FeedAction.Block) }, { send(FeedAction.AskBlock(null)) })
    }
}
