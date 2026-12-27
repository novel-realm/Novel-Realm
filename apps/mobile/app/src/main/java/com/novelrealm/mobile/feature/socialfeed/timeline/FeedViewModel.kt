package com.novelrealm.mobile.feature.socialfeed.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
import com.novelrealm.mobile.core.data.paging.ListSlice
import com.novelrealm.mobile.core.data.paging.readAgain
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.PostViewer
import com.novelrealm.mobile.core.data.publication.SocialFeedRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.map
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGesture
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGestures
import com.novelrealm.mobile.core.ui.postcaption.postVeil
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.socialfeed.paging.PageChanges
import com.novelrealm.mobile.feature.socialfeed.paging.lastReadAgain
import com.novelrealm.mobile.feature.socialfeed.paging.reaches
import com.novelrealm.mobile.feature.socialfeed.paging.withArrivals
import com.novelrealm.mobile.feature.socialfeed.paging.withHead
import com.novelrealm.mobile.feature.socialfeed.paging.withOlder
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class FeedViewModel(
    private val feed: SocialFeedRepository,
    publications: SocialPublicationRepository,
    private val viewer: PostViewer,
    outbox: PostOutboxRepository,
) : ViewModel() {
    private val services = FeedServices(publications, viewer.relationships, viewer.members, outbox)
    private val state = MutableStateFlow(FeedUiState())
    val uiState: StateFlow<FeedUiState> = state.asStateFlow()
    private val moderation = FeedModeration(viewModelScope, services, state) { change -> state.update(change) }
    internal val books = viewer.library?.create(viewModelScope) { moderation.say(it) }
    private val revealing = mutableSetOf<Long>()
    private val hearts = ImmediateGestures<Long>(viewModelScope)
    private var pendingEdit: PostChange.Edited? = null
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
        if (change is PostChange.Edited) pendingEdit = change.takeIf { it.pending }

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
            else -> act(action)
        }
    }

    private fun act(action: FeedAction) {
        when (action) {
            is FeedAction.Opening -> viewer.preview(action.post)
            is FeedAction.React -> react(action.post)
            is FeedAction.Reveal -> reveal(action.post)
            is FeedAction.Say -> moderation.say(action.message)
            is FeedAction.RetryOutbox -> services.outbox.retry(action.key)
            else -> moderation.onAction(action)
        }
    }

    private fun react(drawn: SocialPostResponse) {
        val post = state.value.visible.firstOrNull { it.id == drawn.id } ?: return
        val reveal = post.id in state.value.revealed

        if (post.deleted || post.postVeil(reveal) != null) return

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

        if (!revealing.add(post.id)) return

        viewModelScope.launch {
            try {
                when (val result = services.publications.socialPost(post.id, reveal = true)) {
                    is ApiResult.Success -> result.data.takeUnless { it.spoilerHidden }?.let { open ->
                        state.update { it.revealing(post, open) }
                    }
                    is ApiResult.Error -> moderation.say(result.toUiText())
                }
            } finally {
                revealing.remove(post.id)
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

        since = PageChanges().also { page -> pendingEdit?.let { page.changes += it } }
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

        since = PageChanges().also { page -> pendingEdit?.let { page.changes += it } }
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
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                val publishing = container.composer

                FeedViewModel(publishing.feed, publishing.publications, container.postViewer,
                    publishing.outbox)
            }
        }
    }
}
