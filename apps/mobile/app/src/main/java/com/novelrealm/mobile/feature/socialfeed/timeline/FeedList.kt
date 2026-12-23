package com.novelrealm.mobile.feature.socialfeed.timeline

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.designsystem.text.resolve
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.designsystem.haptics.NrHaptics
import com.novelrealm.mobile.core.designsystem.paging.NrLoadingFooter
import com.novelrealm.mobile.core.designsystem.paging.NrPageError
import com.novelrealm.mobile.core.designsystem.scroll.StayAtTopEffect
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.ui.activity.ActivityArticle
import com.novelrealm.mobile.core.ui.activity.ArticleEvents
import com.novelrealm.mobile.core.ui.activity.PostSkeleton
import com.novelrealm.mobile.core.ui.activity.VeiledRun
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect
import com.novelrealm.mobile.feature.socialfeed.menu.PostSharing
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute
import com.novelrealm.mobile.feature.socialfeed.states.CaughtUpRow
import com.novelrealm.mobile.feature.socialfeed.states.CommunityEmpty
import com.novelrealm.mobile.feature.socialfeed.states.FeedElsewhere
import com.novelrealm.mobile.feature.socialfeed.states.FeedError
import com.novelrealm.mobile.feature.socialfeed.states.FollowingEmpty
import com.novelrealm.mobile.feature.socialfeed.states.OutboxCommands
import com.novelrealm.mobile.feature.socialfeed.states.OutboxRow
import com.novelrealm.mobile.feature.socialfeed.suggestions.SuggestedReadersPanel
import com.novelrealm.mobile.feature.socialfeed.suggestions.SuggestionLinks

/** A page of the Fil: its tab, its state, its own list, and the room the header and « Publier » take over it. */
internal data class FeedPage(val scope: FeedScope, val state: FeedUiState, val list: LazyListState, val top: Dp)

/**
 * What a post of the Fil leads to besides its tab's actions: its menu, the share sheet, the Fil's routes and the
 * ticks a heart and a long press give.
 */
internal data class FeedRowHooks(val navigation: FeedNavigation, val sharing: PostSharing,
    val elsewhere: FeedElsewhere, val menu: (SocialPostResponse) -> Unit, val haptics: NrHaptics)

/**
 * The posts of a tab, newest first, with no divider: the member's posts on their way or failed on top, in the order
 * they leave, even while the tab itself does not load; then the posts, the runs of hidden posts folded into one line,
 * and « Vous êtes à jour » at the end of « Abonnements ». The list starts under the header and ends above « Publier »,
 * so that neither ever covers a post's actions.
 */
@Composable
internal fun FeedList(page: FeedPage, hooks: FeedRowHooks, send: (FeedAction) -> Unit) {
    val state = page.state

    OutboxTopEffect(state, page.list)
    StayAtTopEffect(page.list, state.pulling)

    if (state.loaded && state.canLoadMore) LoadMoreEffect(page.list) { send(FeedAction.More) }

    LazyColumn(Modifier.fillMaxSize(), page.list, PaddingValues(top = page.top, bottom = LIST_END)) {
        outbox(state, hooks, send)

        when {
            !state.loaded && state.error == null -> item(key = "loading") { PostSkeleton() }
            !state.loaded -> filling("error") {
                FeedError(state.error?.resolve().orEmpty(), { send(FeedAction.Refresh) }, it)
            }
            state.visible.isEmpty() && !state.sending -> filling("empty") {
                if (page.scope == FeedScope.Community) CommunityEmpty(it)
                else FollowingEmpty(hooks.elsewhere, { message -> send(FeedAction.Say(message)) }, it)
            }
            else -> posts(page, hooks, send)
        }
    }
}

private fun LazyListScope.filling(key: String, content: @Composable (Modifier) -> Unit) {
    item(key = key) { content(Modifier.fillParentMaxSize()) }
}

private fun LazyListScope.outbox(state: FeedUiState, hooks: FeedRowHooks, send: (FeedAction) -> Unit) {
    val commands = OutboxCommands({ send(FeedAction.RetryOutbox(it)) }, { send(FeedAction.AbandonOutbox(it)) },
        hooks.navigation.editPost)

    items(state.shownOutbox, key = { "$OUTBOX_KEY-${it.key}" }) { OutboxRow(it, commands) }
}

private fun LazyListScope.posts(page: FeedPage, hooks: FeedRowHooks, send: (FeedAction) -> Unit) {
    val state = page.state
    val rows = state.rows
    val carousel = page.scope == FeedScope.Community && rows.size > CAROUSEL_AFTER

    feedRows(if (carousel) rows.take(CAROUSEL_AFTER) else rows, state, hooks, send)

    if (carousel) {
        item(key = "suggestions") {
            val navigation = hooks.navigation

            SuggestedReadersPanel(SuggestionLinks(navigation.member, navigation.message, navigation.readers) {
                send(FeedAction.Say(it))
            })
        }

        feedRows(rows.drop(CAROUSEL_AFTER), state, hooks, send)
    }

    when (val older = state.older) {
        OlderPage.Loading -> item(key = OLDER_KEY) { NrLoadingFooter() }
        is OlderPage.Failed -> item(key = OLDER_KEY) {
            NrPageError(older.error.resolve(), { send(FeedAction.More) })
        }
        OlderPage.Idle -> Unit
    }

    if (page.scope == FeedScope.Following && state.caughtUp) item(key = "end") { CaughtUpRow(hooks.elsewhere) }
}

/** The posts of the Fil, each closed by a full-width hairline, as X parts its posts. */
private fun LazyListScope.feedRows(rows: List<FeedRow>, state: FeedUiState, hooks: FeedRowHooks,
    send: (FeedAction) -> Unit) {
    items(rows, key = { it.key }) { row ->
        Column {
            when (row) {
                is FeedRow.Single -> FeedPost(row.post, !row.post.spoilerHidden && row.post.id in state.revealed,
                    hooks, send)
                is FeedRow.Veiled -> VeiledRun(row.posts.size, { send(FeedAction.Expand(row.posts.map { it.id })) })
            }

            NrDivider()
        }
    }
}

/**
 * A post of the Fil. Its events are kept while the post stays the same: built anew, they would differ from the last
 * ones, and every post shown would compose again whenever anything in the tab changes.
 */
@Composable
private fun FeedPost(post: SocialPostResponse, revealed: Boolean, hooks: FeedRowHooks, send: (FeedAction) -> Unit) {
    val events = remember(post, revealed, hooks, send) { feedEvents(post, revealed, hooks, send) }

    ActivityArticle(post, events, revealed)
}

/** The events of a post of the Fil: every tap answers at once, the heart before the server does. */
private fun feedEvents(post: SocialPostResponse, revealed: Boolean, hooks: FeedRowHooks,
    send: (FeedAction) -> Unit): ArticleEvents {
    val navigation = hooks.navigation
    val haptics = hooks.haptics

    return ArticleEvents(
        author = { navigation.member(post.author.id) },
        book = { post.book?.let { navigation.novel(CommunityNovel(it.novelId, it.novelRef)) } },
        media = { index -> navigation.media(post, index) },
        reveal = { send(FeedAction.Reveal(post)) },
        react = {
            haptics.tick()
            send(FeedAction.React(post))
        },
        open = { navigation.post(PostRoute(post.id, revealed)) },
        menu = {
            haptics.longPress()
            hooks.menu(post)
        },
        card = { width -> navigation.printCard(post, width) },
        reply = { navigation.post(PostRoute(post.id, revealed, focusReply = true)) },
        share = { hooks.sharing.share(post) },
        send = { navigation.send(post) },
    )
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

/** « Communauté » suggests readers once, after this many posts. */
private const val CAROUSEL_AFTER = 15

/** Room under the last post for « Publier »: its size and its margin above and below. */
private val LIST_END = NrSize.field + NrSpace.lg * 2
