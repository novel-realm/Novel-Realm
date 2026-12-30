package com.novelrealm.mobile.feature.socialfeed.timeline

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.card.shown.asArticle
import com.novelrealm.mobile.core.data.likes.LikesTarget
import com.novelrealm.mobile.core.designsystem.hidingheader.NrHidingHeaderState
import com.novelrealm.mobile.core.designsystem.paging.NrLoadingFooter
import com.novelrealm.mobile.core.designsystem.paging.NrPageError
import com.novelrealm.mobile.core.designsystem.scroll.StayAtTopEffect
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.activity.PostArticle
import com.novelrealm.mobile.core.ui.activity.PostSkeleton
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect
import com.novelrealm.mobile.core.ui.postcaption.postVeil
import com.novelrealm.mobile.feature.socialfeed.chrome.FeedHeaderHeight
import com.novelrealm.mobile.feature.socialfeed.likes.PressedHeart
import com.novelrealm.mobile.feature.socialfeed.menu.PostCommands
import com.novelrealm.mobile.feature.socialfeed.menu.PostLinks
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute
import com.novelrealm.mobile.feature.socialfeed.states.FeedEmpty
import com.novelrealm.mobile.feature.socialfeed.states.FeedError
import com.novelrealm.mobile.feature.socialfeed.states.OutboxCommands
import com.novelrealm.mobile.feature.socialfeed.states.OutboxRow
import com.novelrealm.mobile.feature.socialfeed.suggestions.SuggestedReadersPanel
import com.novelrealm.mobile.feature.socialfeed.suggestions.SuggestionLinks

internal data class FeedPage(val state: FeedUiState, val list: LazyListState, val header: NrHidingHeaderState)

internal class FeedRowHooks(val links: PostLinks, val send: (FeedAction) -> Unit,
    val showLikes: (PressedHeart) -> Unit, val menu: (Long) -> Unit)

@Composable
internal fun FeedList(page: FeedPage, posts: List<SocialPostResponse>, hooks: FeedRowHooks) {
    val send = hooks.send
    val state = page.state

    OutboxTopEffect(state, page.list)
    StayAtTopEffect(page.list, state.pulling)

    if (state.loaded && state.canLoadMore) LoadMoreEffect(page.list) { send(FeedAction.More) }

    LazyColumn(Modifier.fillMaxSize(), page.list, PaddingValues(top = FeedHeaderHeight, bottom = LIST_END)) {
        outbox(state, hooks)

        when {
            !state.loaded && state.error == null -> item(key = "loading") { PostSkeleton() }
            !state.loaded -> filling("error") {
                FeedError(state.error?.resolve().orEmpty(), { send(FeedAction.Refresh) }, it)
            }
            posts.isEmpty() && !state.sending -> filling("empty") { FeedEmpty(it) }
            else -> {
                feedRows(posts, state.revealed.keys, hooks)
                olderPage(state.older, send)
            }
        }
    }
}

private fun LazyListScope.filling(key: String, content: @Composable (Modifier) -> Unit) {
    item(key = key) { content(Modifier.fillParentMaxSize()) }
}

private fun LazyListScope.outbox(state: FeedUiState, hooks: FeedRowHooks) {
    val send = hooks.send
    val commands = OutboxCommands({ send(FeedAction.RetryOutbox(it)) }, { send(FeedAction.AbandonOutbox(it)) },
        hooks.links.navigation.correct)

    items(state.shownOutbox, key = { "$OUTBOX_KEY-${it.key}" }) { OutboxRow(it, commands) }
}

private fun LazyListScope.olderPage(older: OlderPage, send: (FeedAction) -> Unit) {
    when (older) {
        OlderPage.Loading -> item(key = OLDER_KEY) { NrLoadingFooter() }
        is OlderPage.Failed -> item(key = OLDER_KEY) {
            NrPageError(older.error.resolve(), { send(FeedAction.More) })
        }
        OlderPage.Idle -> Unit
    }
}

private fun LazyListScope.feedRows(posts: List<SocialPostResponse>, revealed: Set<Long>, hooks: FeedRowHooks) {
    val split = minOf(posts.size, CAROUSEL_AFTER)

    fun rows(start: Int, end: Int) {
        items(posts.subList(start, end), key = { it.id }, contentType = { "post" }) { post ->
            // The scroll and the expanding veil already move neighbouring rows.
            val arrival = if (start == 0) Modifier.animateItem(fadeInSpec = materialAppearance().motion.effect(),
                placementSpec = null, fadeOutSpec = null) else Modifier

            FeedPost(post, !post.spoilerHidden && post.id in revealed, hooks, arrival)
        }
    }

    rows(0, split)

    if (posts.size > split) {
        item(key = "suggestions") {
            val navigation = hooks.links.navigation

            SuggestedReadersPanel(SuggestionLinks(navigation.member, navigation.message, navigation.readers) {
                hooks.send(FeedAction.Say(it))
            })
        }

        rows(split, posts.size)
    }
}

@Composable
private fun FeedPost(post: SocialPostResponse, revealed: Boolean, hooks: FeedRowHooks,
    modifier: Modifier = Modifier) {
    val events = remember(post, revealed, hooks) {
        val navigation = hooks.links.navigation

        val open = { comments: Boolean ->
            hooks.send(FeedAction.Opening(post))
            navigation.post(PostRoute(post.id, revealed, focusReply = comments))
        }

        hooks.links.events(post, PostCommands(
            reveal = { hooks.send(FeedAction.Reveal(post)) },
            react = { hooks.send(FeedAction.React(post)) },
            showLikes = { id, count -> hooks.showLikes(PressedHeart(LikesTarget.Post(id), count, revealed)) },
            open = { open(false) },
            reply = { open(true) },
            menu = { hooks.menu(post.id) },
        ))
    }

    PostArticle(remember(post) { post.asArticle() }, events, modifier, post.postVeil(revealed))
}

/**
 * Brings the list to its top once the member's newest post is on its way, then once a post is sent; a post already
 * seen before the Fil was left does not move the list again on return.
 */
@Composable
private fun OutboxTopEffect(state: FeedUiState, list: LazyListState) {
    val newest = state.shownOutbox.lastOrNull()?.key
    val sent = state.sentId
    var seenPost by rememberSaveable { mutableStateOf(newest) }
    var seenSent by rememberSaveable { mutableStateOf(sent) }

    LaunchedEffect(newest, sent) {
        val moved = newest != null && newest != seenPost || sent != null && sent != seenSent

        seenPost = newest
        seenSent = sent

        if (moved) list.scrollToItem(0)
    }
}

/** Where the posts on their way or failed end in the list, in pixels from its top, zero once none shows. */
internal fun LazyListState.outboxBottom(): Int {
    val last = layoutInfo.visibleItemsInfo.lastOrNull { (it.key as? String)?.startsWith(OUTBOX_KEY) == true }
        ?: return 0

    return last.offset + last.size - layoutInfo.viewportStartOffset
}

private const val OUTBOX_KEY = "outbox"

private const val OLDER_KEY = "older"

private const val CAROUSEL_AFTER = 15

/** Room under the last post for « Publier »: its size and its margin above and below. */
private val LIST_END = NrSize.field + NrSpace.lg * 2
