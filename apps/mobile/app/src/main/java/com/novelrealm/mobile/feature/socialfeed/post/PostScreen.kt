package com.novelrealm.mobile.feature.socialfeed.post

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.client.model.SocialReplyResponse
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrMessageActionSpec
import com.novelrealm.mobile.core.designsystem.frame.NrPhase
import com.novelrealm.mobile.core.designsystem.frame.NrRefresh
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyContent
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.activity.ArticleEvents
import com.novelrealm.mobile.core.ui.activity.PostSkeleton
import com.novelrealm.mobile.core.ui.activity.postVeil
import com.novelrealm.mobile.core.ui.lifecycle.ArrivalEffect
import com.novelrealm.mobile.core.ui.lifecycle.ReadAgainEffect
import com.novelrealm.mobile.core.ui.navigation.MoveWhenResumed
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect
import com.novelrealm.mobile.core.ui.paging.NextPageFooter
import com.novelrealm.mobile.feature.socialfeed.interaction.PostAction
import com.novelrealm.mobile.feature.socialfeed.interaction.PostUiState
import com.novelrealm.mobile.feature.socialfeed.interaction.pendingWithdrawal
import com.novelrealm.mobile.feature.socialfeed.interaction.PostViewModel
import com.novelrealm.mobile.feature.socialfeed.menu.PostSharing
import com.novelrealm.mobile.feature.socialfeed.menu.rememberPostSharing

/** What the page of a post has open over it: the post's sheet, the report, the block, a reply's sheet or report. */
internal sealed interface PostOverlay {
    data object Menu : PostOverlay
    data object Report : PostOverlay
    data object Block : PostOverlay
    data class Reply(val reply: SocialReplyResponse) : PostOverlay
    data class ReplyReport(val reply: SocialReplyResponse) : PostOverlay
}

/** The page's own state: what is open over it, the reply bar's focus, a note the page shows once. */
@Stable
internal class PostPageState(opened: Boolean, focus: Boolean) {
    var overlay by mutableStateOf<PostOverlay?>(null)
    var unveiled by mutableStateOf(opened)
    var focusReply by mutableStateOf(focus)
    var said by mutableStateOf<UiText?>(null)

    companion object {
        val Saver: Saver<PostPageState, Any> = listSaver(
            save = { listOf(it.unveiled, it.focusReply) },
            restore = { PostPageState(it[0], it[1]) },
        )
    }
}

@Composable
private fun rememberPostPageState(route: PostRoute): PostPageState =
    rememberSaveable(route.postId, saver = PostPageState.Saver) { PostPageState(false, route.focusReply) }

/**
 * A post on its own, as X shows it: the focused post, one line, its replies newest first, and the reply bar docked
 * above the keyboard. « … » opens the same sheet as a long press in the Fil.
 */
@Composable
fun PostScreen(route: PostRoute, navigation: PostNavigation, modifier: Modifier = Modifier,
    model: PostViewModel = viewModel(factory = PostViewModel.Factory)) {
    val current by model.uiState.collectAsStateWithLifecycle()
    val page = current.pendingWithdrawal()
    val send = model::onAction
    val local = rememberPostPageState(route)
    val sharing = rememberPostSharing(navigation.feed) { local.said = it }
    val veil = page.post?.postVeil(page.revealed || local.unveiled)
    val hooks = PostHooks(navigation, sharing, local, veil)

    ThreadEffects(route, page, hooks, send)

    val bar = NrTopBarSpec(stringResource(com.novelrealm.mobile.R.string.feed_post_title), navigation.back,
        actions = { PostActionsButton(page, local) })
    // The confirmation of a block says its own failure.
    val told = if (local.overlay == PostOverlay.Block) page.copy(error = null) else page
    val feedback = postFeedback(told, send, navigation.back)

    NrScreen(NrFrame.Detail(bar, bottomBar = { ReplyBarSlot(page, hooks, send) }),
        feedback.copy(notices = postNotices(page, local, send)), modifier) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                page.removed != null -> Unit
                page.post != null -> PostThread(page, hooks, send)
                else -> PostSkeleton(rows = 1)
            }
        }
    }

    page.post?.let { PostOverlays(it, page, hooks, send) }
}

/** What the page's parts share: the way out, the share sheet and the page's own state. */
internal class PostHooks(val navigation: PostNavigation, val sharing: PostSharing, val local: PostPageState,
    val veil: NrVeilReason?)

@Composable
private fun PostActionsButton(page: PostUiState, local: PostPageState) {
    if (page.post?.deleted != false || page.removed != null || page.deleting.isNotEmpty()) return

    NrIconButton(NrIconButtonSpec(
        stringResource(com.novelrealm.mobile.R.string.feed_post_actions_description), Icons.Outlined.MoreVert,
    ),
        { local.overlay = PostOverlay.Menu })
}

@Composable
private fun ReplyBarSlot(page: PostUiState, hooks: PostHooks, send: (PostAction) -> Unit) {
    if (hooks.veil == null && page.removed == null) PostReplyBar(page, hooks.local, send)
}

@Composable
private fun PostThread(page: PostUiState, hooks: PostHooks, send: (PostAction) -> Unit) {
    val post = page.post ?: return
    val list = rememberLazyListState()
    val events = postEvents(post, page, hooks, send)

    val more = { send(PostAction.Replies(post.id, page.revealed, page.nextPage.cursor)) }

    RepliedEffect(page, list)
    ReachedEffect(page, list)

    if (hooks.veil == null && !page.busy && page.nextPage.canStart()) {
        LoadMoreEffect(list, page.nextPage.cursor, more)
    }

    LazyColumn(Modifier.fillMaxSize(), list) {
        item(key = "post") { FocusedPost(post, events, hooks.veil) }

        if (hooks.veil == null) {
            items(page.replies, key = { it.id }) { reply ->
                ReplyRow(reply, ReplyEvents(hooks.navigation.feed.member,
                    { hooks.local.overlay = PostOverlay.Reply(reply) },
                    if (reply.id == page.reached) ({ send(PostAction.Reached) }) else null))
            }

            repliesEnd(page, more)
        }
    }
}

private fun LazyListScope.repliesEnd(page: PostUiState, more: () -> Unit) {
    when {
        page.nextPage.showFooter -> item(key = "more") { NextPageFooter(page.nextPage, more) }
        page.repliesLoaded && page.replies.isEmpty() -> item(key = "empty") {
            EmptyContent(stringResource(com.novelrealm.mobile.R.string.feed_replies_empty),
                Modifier.fillMaxWidth().padding(vertical = NrSpace.xxl), decoration = {})
        }
    }
}

/** A reply just sent, or one a notification leads to, lands first under the post; the list brings it into view. */
@Composable
private fun RepliedEffect(page: PostUiState, list: LazyListState) {
    var seen by rememberSaveable { mutableStateOf(page.landed) }

    LaunchedEffect(page.landed) {
        if (page.landed != null && page.landed != seen) list.animateScrollToItem(1)
        seen = page.landed
    }
}

/** Brings the reply a notification leads to on screen, unless it shows under its post already; its row flashes. */
@Composable
private fun ReachedEffect(page: PostUiState, list: LazyListState) {
    val replies by rememberUpdatedState(page.replies)

    LaunchedEffect(page.reached) {
        val index = replies.indexOfFirst { it.id == page.reached }
        val shown = list.layoutInfo.visibleItemsInfo.any { it.key == page.reached }

        if (index >= 0 && !shown) list.animateScrollToItem(index + 1)
    }
}

@Composable
private fun postEvents(post: SocialPostResponse, page: PostUiState, hooks: PostHooks,
    send: (PostAction) -> Unit): ArticleEvents {
    val feed = hooks.navigation.feed
    val haptics = rememberNrHaptics()
    val menu = {
        haptics.longPress()
        hooks.local.overlay = PostOverlay.Menu
    }

    return ArticleEvents(
        author = { feed.member(post.author.id) },
        book = { post.book?.let { feed.novel(CommunityNovel(it.novelId, it.novelRef)) } },
        media = { index -> feed.media(post, index) },
        reveal = {
            if (post.spoilerHidden) send(PostAction.Read(post.id, true)) else hooks.local.unveiled = true
        },
        react = {
            haptics.tick()
            send(PostAction.React(post, page.revealed))
        },
        open = {},
        menu = menu,
        card = { width -> feed.printCard(post, width) },
        reply = { hooks.local.focusReply = true },
        share = { hooks.sharing.share(post) },
        send = { feed.send(post) },
    )
}

@Composable
private fun ThreadEffects(route: PostRoute, page: PostUiState, hooks: PostHooks, send: (PostAction) -> Unit) {
    val post = page.post
    val dispatch by rememberUpdatedState(send)

    SideEffect(route) {
        if (post == null && page.error == null && page.removed == null) {
            dispatch(PostAction.Read(route.postId, route.revealed))
        }
    }

    ReadAgainEffect(hooks.navigation.readAgain, page.busy) {
        dispatch(PostAction.Refresh(route.postId, route.revealed || page.revealed))
    }

    val open = post?.takeIf { hooks.veil == null && page.removed == null }
    SideEffect(open?.id, page.revealed, page.busy) {
        val waiting = !page.busy && !page.repliesLoaded && page.nextPage.error == null

        if (open != null && waiting) {
            dispatch(PostAction.Replies(open.id, page.revealed, null))
        }
    }

    // A page also asked to read itself again answers that first: the reply may be among those it lacks.
    val rereading by hooks.navigation.readAgain.asked.collectAsStateWithLifecycle()
    ArrivalEffect(hooks.navigation.reply, open != null && page.repliesLoaded && !page.busy && !rereading) { reply ->
        dispatch(PostAction.Reach(route.postId, route.revealed || page.revealed, reply))
    }

    MoveWhenResumed(page.removed != null) { hooks.navigation.back() }
}

/**
 * A post that could not load says why in its place, and one that is gone offers the way out. Over a post on screen,
 * the reason stands above it, for its reading again as for what the member did to it.
 */
@Composable
private fun postFeedback(page: PostUiState, send: (PostAction) -> Unit, back: () -> Unit): NrScreenFeedback {
    val post = page.post
    val refresh = post?.let {
        NrRefresh(page.refreshing) { send(PostAction.Refresh(it.id, page.revealed)) }
    }

    val reason = page.error?.resolve() ?: return NrScreenFeedback(refresh = refresh)
    val failed = page.failed
    val retry = NrMessageActionSpec(stringResource(com.novelrealm.mobile.R.string.common_retry),
        { failed?.let(send) })
    val close = NrMessageActionSpec(stringResource(com.novelrealm.mobile.R.string.common_close),
        { if (post == null) back() else send(PostAction.ClearError) }, icon = Icons.Outlined.Close)

    val message = NrMessage(reason, "", if (failed == null) close else retry)

    return when {
        post == null -> NrScreenFeedback(NrPhase.Error(message))
        failed is PostAction.Refresh -> NrScreenFeedback(NrPhase.Error(message, hasContent = true), refresh)
        else -> NrScreenFeedback(refresh = refresh, banner = message)
    }
}
