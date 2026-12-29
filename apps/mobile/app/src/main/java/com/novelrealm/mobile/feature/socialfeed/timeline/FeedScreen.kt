package com.novelrealm.mobile.feature.socialfeed.timeline

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.hidingheader.NrHidingBarState
import com.novelrealm.mobile.core.designsystem.hidingheader.NrHidingHeaderState
import com.novelrealm.mobile.core.designsystem.hidingheader.nrHidingHeader
import com.novelrealm.mobile.core.designsystem.hidingheader.rememberNrHidingHeaderState
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.notice.reportsTo
import com.novelrealm.mobile.core.designsystem.refresh.PullRefresh
import com.novelrealm.mobile.core.designsystem.refresh.PullRefreshSpec
import com.novelrealm.mobile.core.designsystem.report.NrReportSheet
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetPresence
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.ui.block.BlockMemberDialog
import com.novelrealm.mobile.core.ui.postcaption.postVeil
import com.novelrealm.mobile.core.ui.report.toApiReason
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleAnchor
import com.novelrealm.mobile.feature.socialfeed.chrome.Arrivals
import com.novelrealm.mobile.feature.socialfeed.chrome.ArrivalsPill
import com.novelrealm.mobile.feature.socialfeed.chrome.FeedHeader
import com.novelrealm.mobile.feature.socialfeed.chrome.FeedHeaderHeight
import com.novelrealm.mobile.feature.socialfeed.chrome.FeedHeaderSpec
import com.novelrealm.mobile.feature.socialfeed.chrome.FeedRefreshEffect
import com.novelrealm.mobile.feature.socialfeed.likes.LikesPanel
import com.novelrealm.mobile.feature.socialfeed.likes.PressedHeart
import com.novelrealm.mobile.feature.socialfeed.menu.PostLibraryDialog
import com.novelrealm.mobile.feature.socialfeed.menu.PostLinks
import com.novelrealm.mobile.feature.socialfeed.menu.PostMenuEvents
import com.novelrealm.mobile.feature.socialfeed.menu.PostMenuSheet
import com.novelrealm.mobile.feature.socialfeed.menu.rememberPostLinks
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun FeedScreen(navigation: FeedNavigation, modifier: Modifier = Modifier,
    model: FeedViewModel = viewModel(factory = FeedViewModel.Factory)) {
    val state by model.uiState.collectAsStateWithLifecycle()
    val send = remember(model) { model::onAction }
    val links = rememberPostLinks(navigation, model.books) { send(FeedAction.Say(it)) }
    val list = rememberLazyListState()
    val header = rememberNrHidingHeaderState(with(LocalDensity.current) { FeedHeaderHeight.toPx() })
    val scope = rememberCoroutineScope()
    val merge: () -> Unit = {
        send(FeedAction.ShowArrivals)
        header.show()
        scope.launch {
            withFrameNanos { }
            list.animateScrollToItem(0)
        }
    }

    PostLibraryDialog(model.books, navigation)
    FeedRefreshEffect(onResume = { send(FeedAction.Refresh) }) { send(FeedAction.Poll) }
    BarEffects(list, header, navigation.bottomBar)
    LaunchedEffect(navigation.scrollToTop, send) { navigation.scrollToTop.collect { merge() } }

    Box(modifier.fillMaxSize().clipToBounds().nrHidingHeader(header)) {
        PullRefresh(PullRefreshSpec(state.pulling, true, { send(FeedAction.Pull) },
            PaddingValues(top = FeedHeaderHeight))) {
            FeedContent(FeedPage(state, list, header), links, send)
        }

        FeedHeader(FeedHeaderSpec(navigation.readers, navigation.messages, navigation.unreadMessages, navigation.bell),
            Modifier.offset { IntOffset(0, header.offset.roundToInt()) })

        val authors = remember(state.pending) { state.pending.filterNot { it.deleted }.map { it.author } }

        ArrivalsPill(Arrivals(state.pending.size, authors, merge), Modifier.align(Alignment.TopCenter).offset {
            val shown = (header.heightPx + header.offset).roundToInt()

            IntOffset(0, maxOf(shown, list.outboxBottom()) + NrSpace.md.roundToPx())
        })

        navigation.dock?.let { BubbleAnchor(it, list, merge, Modifier.align(Alignment.BottomEnd).padding(NrSpace.lg)) }
        NrSnackbarHost(NrNoticeQueue(state.shownNotices) { id, result -> send(FeedAction.Noticed(id, result)) },
            Modifier.align(Alignment.BottomCenter).reportsTo(navigation.dock?.notices))
    }
}

@Composable
private fun BarEffects(list: LazyListState, header: NrHidingHeaderState, bottomBar: NrHidingBarState?) {
    DisposableEffect(bottomBar, header, list) {
        header.pinned = { !list.canScrollBackward }
        bottomBar?.follow(header)

        onDispose { bottomBar?.release(header) }
    }

    LaunchedEffect(header, list) {
        snapshotFlow { list.canScrollBackward }.collect { if (!it) header.show() }
    }
}

@Composable
internal fun FeedContent(page: FeedPage, links: PostLinks, send: (FeedAction) -> Unit) {
    var menu by remember { mutableStateOf<Long?>(null) }
    var likes by rememberSerializable { mutableStateOf<PressedHeart?>(null) }
    val hooks = remember(links, send) { FeedRowHooks(links, send, { likes = it }) { menu = it } }

    val state = page.state
    val posts = remember(state.posts, state.removed, state.silenced, state.deleting, state.revealed) { state.visible }
    val sheet = menu != null || likes != null || state.reporting != null || state.blocking != null

    SideEffect(sheet) { if (sheet) page.header.show() }

    FeedList(page, posts, hooks)

    val chosen = menu?.let { id -> posts.firstOrNull { it.id == id && !it.deleted } }

    SideEffect(chosen == null) { if (chosen == null) menu = null }

    NrSheetPresence(chosen, { menu = null }) { post, exit ->
        PostMenuSheet(post, post.postVeil(post.id in state.revealed), PostMenuEvents(
            delete = { send(FeedAction.Delete(post)) }, hide = { send(FeedAction.Hide(post)) },
            mute = { send(FeedAction.Mute(post)) }, report = { send(FeedAction.AskReport(post)) },
            block = { send(FeedAction.AskBlock(post)) }, pin = { send(FeedAction.Pin(post)) },
            edit = { links.navigation.editPost(post) }, download = { links.sharing.save(post) },
        ), exit)
    }

    NrSheetPresence(likes, { likes = null }) { heart, exit -> LikesPanel(heart, links.navigation.member, exit) }

    FeedSheets(state, send)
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
