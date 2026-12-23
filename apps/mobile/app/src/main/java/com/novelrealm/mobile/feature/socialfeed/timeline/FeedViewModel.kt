package com.novelrealm.mobile.feature.socialfeed.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
import com.novelrealm.mobile.core.data.paging.ListSlice
import com.novelrealm.mobile.core.data.paging.READ_AGAIN_ROWS
import com.novelrealm.mobile.core.data.paging.readAgain
import com.novelrealm.mobile.core.data.publication.FeedTabStore
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.SocialFeedRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.publication.after
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.map
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGesture
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGestures
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A tab of the Fil. A heart answers at once and rolls back if the server refuses it; what the post's own page or the
 * other tab does to a post applies here as it happens.
 */
class FeedViewModel(
    private val feed: SocialFeedRepository,
    publications: SocialPublicationRepository,
    relationships: RelationshipRepository,
    members: MemberRepository,
    outbox: PostOutboxRepository,
    private val tabs: FeedTabStore? = null,
) : ViewModel() {
    private val services = FeedServices(publications, relationships, members, outbox)
    private val state = MutableStateFlow(FeedUiState(remembered = tabs?.read()?.let(::scopeNamed)))
    val uiState: StateFlow<FeedUiState> = state.asStateFlow()
    private val moderation = FeedModeration(viewModelScope, services, state) { change -> state.update(change) }
    private val hearts = ImmediateGestures<Long>(viewModelScope)
    private var since = PageChanges()
    private var olderPage: Job? = null

    init {
        viewModelScope.launch { services.outbox.posts.collect { posts -> state.update { it.copy(outbox = posts) } } }
        viewModelScope.launch {
            services.outbox.sentUnread.collect { _ ->
                state.update { it.copy(awaitsSent = true) }
                onAction(FeedAction.Refresh)
            }
        }

        viewModelScope.launch {
            services.relationships.restrictionChanges.collect { change ->
                if (change.active) forgetAuthor(change.memberId)
                state.update { it.afterRestriction(change) }
            }
        }

        viewModelScope.launch {
            services.publications.changes.collect { change -> applyChange(change) }
        }
    }

    /** A mute or block can come from any screen. Discard older copies even during a refresh. */
    private fun forgetAuthor(id: Long) {
        if (state.value.busy) since.restricted += id

        state.update { current ->
            current.copy(posts = current.posts.filterNot { it.author.id == id },
                pending = current.pending.filterNot { it.author.id == id },
                revealed = current.revealed.filterValues { it.author.id != id })
        }
    }

    /** The page on its way may have left the server before [change]. */
    private fun applyChange(change: PostChange) {
        if (state.value.busy) since.changes += change

        state.update { it.applied(change) }
    }

    fun onAction(action: FeedAction) {
        when (action) {
            FeedAction.Refresh -> refresh()
            FeedAction.Poll -> readHead(state.value.posts.firstOrNull())
            FeedAction.More -> readOlder()
            FeedAction.ShowArrivals -> state.update { it.withArrivals() }
            FeedAction.Pull -> pull()
            is FeedAction.Replace -> state.update { it.withPost(action.post) }
            is FeedAction.Expand -> state.update { it.copy(opened = it.opened + action.posts) }
            else -> act(action)
        }
    }

    private fun act(action: FeedAction) {
        when (action) {
            is FeedAction.React -> react(action.post)
            is FeedAction.Reveal -> reveal(action.post)
            is FeedAction.Shown -> tabs?.write(action.scope.name)
            is FeedAction.Say -> moderation.say(action.message)
            is FeedAction.RetryOutbox -> services.outbox.retry(action.key)
            else -> moderation.onAction(action)
        }
    }

    /**
     * The heart changes on the tap; the server's answer then sets the count, or the heart goes back with a notice. A
     * quick tap can carry the post as it was drawn before the last answer: the tab says what it is now.
     */
    private fun react(drawn: SocialPostResponse) {
        val post = state.value.posts.firstOrNull { it.id == drawn.id } ?: drawn

        if (post.deleted) return

        val reveal = post.id in state.value.revealed

        hearts.run(post.id, ImmediateGesture(
            show = { state.update { it.toggledHeart(post.id) } },
            undo = { _ ->
                state.update { it.hearted(post.id, post.reacted, post.reactionCount) }
                moderation.say(UiText.Resource(R.string.feed_like_failed_message))
            },
            send = { services.publications.postReaction(post.id, post.reacted, reveal) },
        )) { answer -> state.update { it.hearted(post.id, answer.reacted, answer.reactionCount) } }
    }

    private fun reveal(post: SocialPostResponse) {
        if (!post.spoilerHidden) {
            state.update { it.revealing(post, post) }

            return
        }

        viewModelScope.launch {
            when (val result = services.publications.socialPost(post.id, reveal = true)) {
                is ApiResult.Success -> result.data.takeUnless { it.spoilerHidden }?.let { open ->
                    state.update { it.revealing(post, open) }
                }
                is ApiResult.Error -> moderation.say(result.toUiText())
            }
        }
    }

    private fun pull() {
        state.update { it.withArrivals() }
        state.update { it.copy(pulling = true) }
        refresh()

        if (!state.value.busy) state.update { it.copy(pulling = false) }
    }

    /** The newest posts do not wait for an older page still on its way: the end of the list asks for it again. */
    private fun refresh() {
        if (state.value.older == OlderPage.Loading) {
            olderPage?.cancel()
            state.update { it.copy(busy = false, older = OlderPage.Idle) }
        }

        readHead(state.value.lastReadAgain)
    }

    /**
     * Reads the Fil again from its first post down to [boundary]. Whatever failed before, the older page included, the
     * newest posts come first: a refresh that fails with posts shown says so once, in a notice, until one succeeds. One
     * cut before it met the posts shown fails too, as posts would be missing between the two.
     */
    private fun readHead(boundary: SocialPostResponse?) {
        if (state.value.busy) return

        val last = boundary ?: state.value.pending.lastOrNull()
        val first = state.value.posts.firstOrNull()

        since = PageChanges()
        state.update { it.copy(busy = true, error = it.error.takeIf { _ -> it.loaded }) }
        viewModelScope.launch {
            val read = readAgain(SocialPostResponse::id, ::slice, joins = { rows -> rows.reaches(first) }) { rows ->
                rows.reaches(last)
            }

            val rows = since.newest(read.dataOrNull()?.items.orEmpty())

            when (read) {
                is ApiResult.Error -> {
                    val unsaid = state.value.error == null && state.value.loaded

                    state.update { it.copy(busy = false, pulling = false, error = read.toUiText()) }

                    if (unsaid) moderation.offerRetry { onAction(FeedAction.Refresh) }
                }
                is ApiResult.Success -> state.update { it.withHead(rows, read.data.cursor) }
            }
        }
    }

    /** The page after the posts shown, which the end of the list asks for and, once it failed, offers to read again. */
    private fun readOlder() {
        val cursor = state.value.cursor

        if (state.value.busy || cursor == null) return

        since = PageChanges()
        state.update { it.copy(busy = true, older = OlderPage.Loading) }
        olderPage = viewModelScope.launch {
            val read = slice(cursor)
            val rows = since.applied(read.dataOrNull()?.items.orEmpty())

            when (read) {
                is ApiResult.Error -> state.update { it.copy(busy = false, older = OlderPage.Failed(read.toUiText())) }
                is ApiResult.Success -> state.update { it.withOlder(rows, read.data.cursor) }
            }
        }
    }

    private suspend fun slice(cursor: String?): ApiResult<ListSlice<SocialPostResponse, String>> =
        feed.page(cursor).map { ListSlice(it.items, it.nextCursor) }

    companion object {
        fun factory(scope: FeedScope) = viewModelFactory {
            initializer {
                val container = appContainer()
                val publishing = container.composer

                FeedViewModel(container.feedRepository(scope == FeedScope.Community),
                    container.socialPublicationRepository, container.relationshipRepository, container.memberRepository,
                    publishing.outbox, publishing.tabs)
            }
        }
    }
}

/**
 * What happened since a page was asked for, which its answer may not know: it would bring back a post deleted
 * meanwhile, or the posts of a member just muted, and leave out the one just published.
 */
private class PageChanges {
    val changes = mutableListOf<PostChange>()
    val restricted = mutableSetOf<Long>()

    fun applied(rows: List<SocialPostResponse>): List<SocialPostResponse> =
        changes.fold(rows.filterNot { it.author.id in restricted }) { posts, change -> posts.after(change) }

    /** The newest posts, under those the member published since. */
    fun newest(rows: List<SocialPostResponse>): List<SocialPostResponse> {
        val read = rows.mapTo(mutableSetOf()) { it.id }
        val published = changes.filterIsInstance<PostChange.Published>().map { it.post }.filterNot { it.id in read }

        return applied(published.asReversed() + rows)
    }
}

private fun scopeNamed(name: String): FeedScope? = FeedScope.entries.firstOrNull { it.name == name }

/** Whether these posts, newest first, go down to [post]: always when there is none to meet. */
private fun List<SocialPostResponse>.reaches(post: SocialPostResponse?): Boolean =
    post == null || lastOrNull()?.isLaterThan(post) == false

/** The last post a refresh reads again, however far down the member went. */
private val FeedUiState.lastReadAgain: SocialPostResponse?
    get() = posts.getOrNull(READ_AGAIN_ROWS - 1) ?: posts.lastOrNull()

/** The arrivals of a poll wait above the posts; those of a pull show at once, as the member asked for them. */
private fun FeedUiState.withHead(rows: List<SocialPostResponse>, cursor: String?): FeedUiState {
    val sent = rows.firstOrNull { it.mine }?.id?.takeIf { awaitsSent }
    val page = refreshed(rows, cursor).let { if (pulling) it.withArrivals() else it }

    return page.copy(loaded = true, busy = false, pulling = false, error = null,
        older = OlderPage.Idle, sentId = sent ?: sentId, awaitsSent = false)
}

private fun FeedUiState.withOlder(rows: List<SocialPostResponse>, cursor: String?): FeedUiState =
    copy(posts = (posts + rows).distinctBy { it.id }, cursor = cursor, busy = false, older = OlderPage.Idle)

private fun FeedUiState.withArrivals(): FeedUiState =
    copy(posts = (pending + posts).distinctBy { row -> row.id }, pending = emptyList())

private fun FeedUiState.withPost(post: SocialPostResponse): FeedUiState =
    copy(posts = posts.map { if (it.id == post.id) post else it })
