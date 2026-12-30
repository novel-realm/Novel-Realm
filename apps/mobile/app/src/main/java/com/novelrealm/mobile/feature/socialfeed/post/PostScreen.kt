package com.novelrealm.mobile.feature.socialfeed.post

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.card.shown.asArticle
import com.novelrealm.mobile.core.data.likes.LikesTarget
import com.novelrealm.mobile.core.designsystem.appbar.NrCoverBar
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
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetPresence
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.activity.ArticleEvents
import com.novelrealm.mobile.core.ui.activity.PostArticle
import com.novelrealm.mobile.core.ui.activity.PostSkeleton
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.core.ui.avatar.identity
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionEvents
import com.novelrealm.mobile.core.ui.comment.discussion.backAction
import com.novelrealm.mobile.core.ui.comment.list.DiscussionLayout
import com.novelrealm.mobile.core.ui.comment.list.DiscussionPanel
import com.novelrealm.mobile.core.ui.lifecycle.ArrivalEffect
import com.novelrealm.mobile.core.ui.lifecycle.ReadAgainEffect
import com.novelrealm.mobile.core.ui.navigation.MoveWhenResumed
import com.novelrealm.mobile.feature.socialfeed.chrome.FeedRefreshEffect
import com.novelrealm.mobile.feature.socialfeed.interaction.PostAction
import com.novelrealm.mobile.feature.socialfeed.interaction.PostUiState
import com.novelrealm.mobile.feature.socialfeed.interaction.PostViewModel
import com.novelrealm.mobile.feature.socialfeed.interaction.withPendingRemovals
import com.novelrealm.mobile.feature.socialfeed.likes.LikesPanel
import com.novelrealm.mobile.feature.socialfeed.likes.PressedHeart
import com.novelrealm.mobile.feature.socialfeed.menu.PostCommands
import com.novelrealm.mobile.feature.socialfeed.menu.PostLibraryDialog
import com.novelrealm.mobile.feature.socialfeed.menu.PostLinks
import com.novelrealm.mobile.feature.socialfeed.menu.rememberPostLinks

internal enum class PostOverlay { Menu, Report, Block }

@Stable
internal class PostPageState(focus: Boolean) {
    var overlay by mutableStateOf<PostOverlay?>(null)
    var focusComments by mutableStateOf(focus)
    var said by mutableStateOf<UiText?>(null)

    companion object {
        val Saver = Saver<PostPageState, Boolean>(save = { it.focusComments }, restore = { PostPageState(it) })
    }
}

@Composable
private fun rememberPostPageState(route: PostRoute) =
    rememberSaveable(route.postId, saver = PostPageState.Saver) { PostPageState(route.focusReply) }

internal class PostHooks(val navigation: PostNavigation, val links: PostLinks, val local: PostPageState,
    val events: DiscussionEvents, val showLikes: (PressedHeart) -> Unit)

@Composable
fun PostScreen(route: PostRoute, navigation: PostNavigation, modifier: Modifier = Modifier,
    model: PostViewModel = viewModel(factory = PostViewModel.Factory)) {
    val current by model.uiState.collectAsStateWithLifecycle()
    val page = current.withPendingRemovals()
    val send = remember(model) { model::onAction }
    val local = rememberPostPageState(route)
    val links = rememberPostLinks(navigation.feed, model.books) { local.said = it }
    var likes by rememberSerializable(route.postId) { mutableStateOf<PressedHeart?>(null) }
    val showLikes: (PressedHeart) -> Unit = { likes = it }
    val events = remember(navigation, send, page.revealed, showLikes) {
        navigation.discussionEvents(page.revealed, showLikes, send)
    }

    val hooks = PostHooks(navigation, links, local, events, showLikes)

    PostLibraryDialog(model.books, navigation.feed)
    ThreadEffects(route, page, hooks, send)
    PostContent(page, hooks, send, modifier)

    page.post?.takeUnless { it.deleted }?.let { PostOverlays(it, page, hooks, send) }
    NrSheetPresence(likes, { likes = null }) { heart, exit -> LikesPanel(heart, navigation.feed.member, exit) }
}

internal fun PostNavigation.discussionEvents(revealed: Boolean, showLikes: (PressedHeart) -> Unit,
    send: (PostAction) -> Unit): DiscussionEvents {
    val showReplyLikes = { id: Long, count: Long ->
        showLikes(PressedHeart(LikesTarget.Reply(id), count, revealed))
    }

    return DiscussionEvents(palette, showReplyLikes) { action ->
        if (action is DiscussionAction.OpenUser) feed.member(action.userId) else send(PostAction.Comment(action))
    }
}

@Composable
internal fun PostContent(page: PostUiState, hooks: PostHooks, send: (PostAction) -> Unit,
    modifier: Modifier = Modifier) {
    val back = hooks.navigation.back
    val told = if (hooks.local.overlay == PostOverlay.Block) page.copy(error = null) else page
    val feedback = postFeedback(told, send, back)
    val fallback = if (page.post == null) NrTopBarSpec("", back) else null
    val frame = NrFrame.Detail(fallback, underStatusBar = fallback == null)

    NrScreen(frame, feedback.copy(notices = postNotices(page, hooks.local, send)), modifier) { padding ->
        if (page.post != null) PostThread(page, hooks, send, Modifier.fillMaxSize().padding(padding))
        else if (page.removed == null) PostSkeleton(Modifier.padding(padding), rows = 1)
    }
}

@Composable
private fun PostActionsButton(page: PostUiState, local: PostPageState) {
    if (page.post?.deleted != false || page.removed != null || page.deleting.isNotEmpty()) return

    NrIconButton(NrIconButtonSpec(
        stringResource(com.novelrealm.mobile.R.string.feed_post_actions_description), Icons.Outlined.MoreVert,
    ),
        { local.overlay = PostOverlay.Menu })
}

@Composable
private fun PostThread(page: PostUiState, hooks: PostHooks, send: (PostAction) -> Unit,
    modifier: Modifier = Modifier) {
    val post = page.post ?: return
    val list = rememberLazyListState()
    val events = postEvents(post, page, hooks, send)
    var inset by remember { mutableIntStateOf(0) }
    val local = hooks.local
    val discussion = page.discussion

    BackHandler(discussion.composerOpen && !discussion.isSending) { hooks.events.send(discussion.backAction()) }

    LaunchedEffect(local.focusComments, page.open, discussion.isLoading) {
        if (local.focusComments && page.open && !discussion.isLoading) {
            list.animateScrollToItem(1, -inset)
            local.focusComments = false
        }
    }

    BoxWithConstraints(modifier) {
        val display = remember(post) { post.asArticle() }
        val article: @Composable () -> Unit = { PostArticle(display, events, veil = page.veil) }

        if (page.open) {
            val top = with(LocalDensity.current) { inset.toDp() }
            val layout = DiscussionLayout.Viewport(maxHeight, list = list, topInset = top) { article() }

            DiscussionPanel(discussion, layout, hooks.events, Modifier.fillMaxSize())
        } else LazyColumn(Modifier.fillMaxSize(), list) { item { article() } }

        val title = if (post.deleted) null else post.author.identity.displayName()
        Box(Modifier.onSizeChanged { inset = it.height }) {
            NrCoverBar(title, list, hooks.navigation.back) { PostActionsButton(page, local) }
        }
    }
}

private fun postEvents(post: SocialPostResponse, page: PostUiState, hooks: PostHooks,
    send: (PostAction) -> Unit): ArticleEvents =
    hooks.links.events(post, PostCommands(
        reveal = {
            if (page.veil == NrVeilReason.Beyond) send(PostAction.Read(post.id, true))
            else send(PostAction.Unveil)
        },
        react = { send(PostAction.React(post, page.revealed)) },
        showLikes = { id, count -> hooks.showLikes(PressedHeart(LikesTarget.Post(id), count, page.revealed)) },
        menu = { hooks.local.overlay = PostOverlay.Menu },
        reply = { hooks.local.focusComments = true },
    ))

@Composable
private fun ThreadEffects(route: PostRoute, page: PostUiState, hooks: PostHooks, send: (PostAction) -> Unit) {
    val dispatch by rememberUpdatedState(send)

    SideEffect(route) {
        if (page.post == null && page.error == null && page.removed == null) {
            dispatch(PostAction.Read(route.postId, route.revealed))
        }
    }

    if (page.post != null) FeedRefreshEffect { dispatch(PostAction.Poll) }

    ReadAgainEffect(hooks.navigation.readAgain, page.busy) { dispatch(PostAction.Refresh) }

    val rereading by hooks.navigation.readAgain.asked.collectAsStateWithLifecycle()
    val ready = page.open && !page.discussion.isLoading && !page.busy && !rereading

    ArrivalEffect(hooks.navigation.reply, ready) { id -> hooks.events.send(DiscussionAction.Reveal(id)) }
    MoveWhenResumed(page.removed != null) { hooks.navigation.back() }
}

@Composable
private fun postFeedback(page: PostUiState, send: (PostAction) -> Unit, back: () -> Unit): NrScreenFeedback {
    val post = page.post
    val refresh = post?.let {
        NrRefresh(page.refreshing) { send(PostAction.Refresh) }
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
        failed == PostAction.Refresh -> NrScreenFeedback(NrPhase.Error(message, hasContent = true), refresh)
        else -> NrScreenFeedback(refresh = refresh, banner = message)
    }
}
