package com.novelrealm.mobile.feature.socialfeed.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
import com.novelrealm.mobile.core.data.publication.FeedTabStore
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.SocialFeedRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.di.appContainer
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
    private val hearts = mutableSetOf<Long>()
    private val removalsDuringPage = mutableListOf<PostChange.Removal>()
    private val hiddenDuringPage = mutableSetOf<Long>()

    init {
        viewModelScope.launch { services.outbox.posts.collect { posts -> state.update { it.copy(outbox = posts) } } }
        viewModelScope.launch { services.outbox.sent.collect { post -> state.update { it.withSent(post) } } }
        viewModelScope.launch { services.relationships.blockedMembers.collect(::forgetAuthor) }
        viewModelScope.launch {
            services.relationships.muteChanges.collect { change ->
                if (change.muted) forgetAuthor(change.memberId)
                state.update { current ->
                    val authors = current.silenced
                    current.copy(silenced = if (change.muted) authors + change.memberId else authors - change.memberId)
                }
            }
        }

        viewModelScope.launch {
            services.publications.changes.collect { change -> applyChange(change) }
        }
    }

    private data class Request(val cursor: String?, val older: Boolean, val boundary: SocialPostResponse?,
        val rows: List<SocialPostResponse> = emptyList())

    private var failed: Request? = null

    /** A mute or block can come from any screen. Discard older copies even during a refresh. */
    private fun forgetAuthor(id: Long) {
        if (state.value.busy) hiddenDuringPage += id

        failed = failed?.let { it.copy(rows = it.rows.filterNot { post -> post.author.id == id }) }
        state.update { current ->
            current.copy(posts = current.posts.filterNot { it.author.id == id },
                pending = current.pending.filterNot { it.author.id == id },
                revealed = current.revealed.filterValues { it.author.id != id })
        }
    }

    /** A refresh can have rows in a pending response, or saved for a retry, outside the visible tab. */
    private fun applyChange(change: PostChange) {
        if (change is PostChange.Removal) {
            if (state.value.busy) removalsDuringPage += change
            else failed = failed?.let { it.copy(rows = it.rows.afterRemoval(change)) }
        }

        state.update { it.applied(change) }
    }

    fun onAction(action: FeedAction) {
        when (action) {
            FeedAction.Refresh -> start(false, state.value.posts.lastOrNull())
            FeedAction.Poll -> start(false, state.value.posts.firstOrNull())
            FeedAction.More -> start(true, null)
            FeedAction.ShowArrivals -> state.update { it.withArrivals() }
            FeedAction.Pull -> pull()
            FeedAction.Retry -> failed?.let(::load)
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
            is FeedAction.AbandonOutbox -> services.outbox.abandon(action.key)
            else -> moderation.onAction(action)
        }
    }

    /**
     * The heart changes on the tap; the server's answer then sets the count, or the heart goes back with a notice. A
     * second tap while the first is on its way waits for it.
     */
    private fun react(post: SocialPostResponse) {
        if (post.deleted || !hearts.add(post.id)) return

        val reveal = post.id in state.value.revealed

        state.update { it.toggledHeart(post.id) }
        viewModelScope.launch {
            when (val result = services.publications.postReaction(post.id, post.reacted, reveal)) {
                is ApiResult.Success -> state.update {
                    it.hearted(post.id, result.data.reacted, result.data.reactionCount)
                }
                is ApiResult.Error -> {
                    state.update { it.hearted(post.id, post.reacted, post.reactionCount) }
                    moderation.say(com.novelrealm.mobile.core.designsystem.text.UiText.Resource(
                        com.novelrealm.mobile.R.string.feed_like_failed_message))
                }
            }

            hearts.remove(post.id)
        }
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
                is ApiResult.Error -> moderation.say(result.feedMessage())
            }
        }
    }

    private fun pull() {
        state.update { it.withArrivals() }
        state.update { it.copy(pulling = true) }
        start(false, state.value.posts.lastOrNull())

        if (!state.value.busy) state.update { it.copy(pulling = false) }
    }

    /** A refresh or a poll first tries again what failed, so that the Fil recovers on its own once back online. */
    private fun start(older: Boolean, boundary: SocialPostResponse?) {
        val retry = failed.takeUnless { older }

        if (retry != null) return load(retry)

        val cursor = state.value.cursor.takeIf { older }

        val lastPending = state.value.pending.lastOrNull().takeUnless { older }

        if (failed == null && (!older || cursor != null)) load(Request(cursor, older, boundary ?: lastPending))
    }

    private fun load(request: Request) {
        if (state.value.busy) return
        state.update { current ->
            current.copy(busy = true, error = current.error.takeIf { current.loaded },
                older = if (request.older) OlderPage.Loading else current.older)
        }

        viewModelScope.launch {
            var next: Request? = request

            while (next != null) next = readPage(next)
        }
    }

    /**
     * A refresh that fails with posts shown says so once, in a notice, until one succeeds again; the page after says so
     * at the end of the list.
     */
    private suspend fun readPage(request: Request): Request? {
        when (val result = feed.page(request.cursor)) {
            is ApiResult.Error -> {
                val first = state.value.error == null && state.value.loaded && !request.older

                failed = request.copy(rows = reconcile(request.rows))
                state.update {
                    it.copy(busy = false, pulling = false, error = result.feedMessage(),
                        older = if (request.older) OlderPage.Failed else it.older)
                }

                if (first) moderation.offerRetry { onAction(FeedAction.Retry) }
            }
            is ApiResult.Success -> {
                val page = result.data
                val rows = reconcile(request.rows + page.items)
                val boundary = request.boundary

                if (page.nextCursor != null && boundary != null && rows.lastOrNull()?.isLaterThan(boundary) != false) {
                    return request.copy(cursor = page.nextCursor, rows = rows)
                }

                failed = null
                state.update { it.withPage(request.older, rows, page.nextCursor) }
            }
        }

        return null
    }

    private fun reconcile(rows: List<SocialPostResponse>): List<SocialPostResponse> {
        val visible = if (hiddenDuringPage.isEmpty()) rows else rows.filterNot { it.author.id in hiddenDuringPage }
        val updated = removalsDuringPage.fold(visible) { posts, change -> posts.afterRemoval(change) }
        hiddenDuringPage.clear()
        removalsDuringPage.clear()

        return updated
    }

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

private fun scopeNamed(name: String): FeedScope? = FeedScope.entries.firstOrNull { it.name == name }

private fun FeedUiState.withPage(older: Boolean, rows: List<SocialPostResponse>, cursor: String?): FeedUiState {
    val page = if (older) copy(posts = (posts + rows).distinctBy { it.id }, cursor = cursor)
        else refreshed(rows, cursor)

    return page.copy(loaded = true, busy = false, pulling = false, error = null, older = OlderPage.Idle)
}

/** A post the member sent shows on top, where it was waiting, once the server has it. */
private fun FeedUiState.withSent(post: SocialPostResponse): FeedUiState =
    if (post.id in removed) this else copy(posts = (listOf(post) + posts).distinctBy { it.id }, sentId = post.id)

private fun FeedUiState.withArrivals(): FeedUiState =
    copy(posts = (pending + posts).distinctBy { row -> row.id }, pending = emptyList())

private fun FeedUiState.withPost(post: SocialPostResponse): FeedUiState =
    copy(posts = posts.map { if (it.id == post.id) post else it })
