package com.novelrealm.mobile.feature.reader.comment.discussion

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.CreateChapterCommentRequest
import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.SourceKind
import com.novelrealm.mobile.core.data.account.MentionPlace
import com.novelrealm.mobile.core.data.discussion.CommentRepository
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.comment.actions.afterVote
import com.novelrealm.mobile.core.ui.discussion.COMMENT_REMOVED
import com.novelrealm.mobile.core.ui.gif.GifFavoriteSet
import com.novelrealm.mobile.core.ui.noticequeue.DeferredCommits
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.reader.comment.composer.ChapterCommentComposer
import com.novelrealm.mobile.feature.reader.comment.composer.CommentDraft
import com.novelrealm.mobile.feature.reader.comment.composer.CommentDraftRecovery
import com.novelrealm.mobile.feature.reader.comment.composer.slot
import com.novelrealm.mobile.feature.reader.comment.composer.withRecovered
import com.novelrealm.mobile.feature.reader.comment.paging.ChapterCommentPages
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The discussion of a chapter, shown in the flow of the chapter itself, and its composer. Mutations update the threads
 * locally, with the rules of the server, rather than reloading them: a reload would send the reader back to the top of
 * the page right after replying. The changes other readers make arrive live while the discussion is shown.
 */
class ChapterCommentsViewModel internal constructor(
    private val chapterId: Long,
    private val commentRepository: CommentRepository,
    private val updates: DiscussionUpdatesRepository,
    private val composerStore: DiscussionComposerStore,
    drafts: DraftFolder? = null,
) : ViewModel() {

    private val mutableUiState = MutableStateFlow(ChapterCommentsUiState())
    val uiState: StateFlow<ChapterCommentsUiState> = mutableUiState.asStateFlow()

    private val removals = DeferredCommits<Long>(viewModelScope) { pending ->
        mutableUiState.update { it.copy(removals = pending) }
    }

    private val mentions = MentionAutocomplete(
        suggestions = composerStore::mentionSuggestions,
        scope = viewModelScope,
        place = {
            MentionPlace.Chapter(chapterId, replyTo = (uiState.value.target as? ComposerTarget.Reply)?.toCommentId)
        },
    ) { mentions -> mutableUiState.update { it.copy(mentions = mentions) } }

    private val pages = ChapterCommentPages(chapterId, commentRepository, viewModelScope, mutableUiState::update)
    private val composer = ChapterCommentComposer(uiState, mentions, ::refreshGifs, mutableUiState::update)
    private val recovery = CommentDraftRecovery(drafts, chapterId, viewModelScope,
        CreateChapterCommentRequest.serializer())
    private var revealed = false

    init {
        pages.start(updates, mutableUiState.subscriptionCount) { uiState.value }
        refreshGifs()
        viewModelScope.launch {
            composerStore.gifFavorites().collect { favorites ->
                mutableUiState.update { it.copy(gifFavorites = GifFavoriteSet(favorites)) }
            }
        }

        viewModelScope.launch {
            composerStore.currentUser().dataOrNull()?.let { me ->
                mutableUiState.update { it.copy(myUserId = me.id, myAvatarUrl = me.avatarUrl, myPseudo = me.pseudo) }
            }
        }
    }

    private fun refreshGifs() {
        viewModelScope.launch {
            val available = composerStore.gifsAvailable()
            mutableUiState.update { it.copy(gifAvailable = available) }
        }
    }

    fun onAction(action: ChapterCommentsAction) {
        when (action) {
            is ChapterCommentsAction.Seen -> viewModelScope.launch {
                updates.markSeen(SourceKind.CHAPTER_COMMENT, action.commentId)
            }
            ChapterCommentsAction.Retry -> pages.load()
            ChapterCommentsAction.LoadMore -> pages.loadMore(uiState.value)
            ChapterCommentsAction.Send -> send()
            is ChapterCommentsAction.FinishRemoval -> removals.resolve(action.noticeId, action.undo)
            ChapterCommentsAction.ShowArrivals, ChapterCommentsAction.HighlightShown ->
                mutableUiState.update { it.withHighlight(shown = action == ChapterCommentsAction.HighlightShown) }
            is ChapterCommentsAction.Delete -> removals.stage(action.comment.id, COMMENT_REMOVED) {
                val result = commentRepository.delete(action.comment.id)
                mutableUiState.update { it.afterDeletion(action, result) }
            }
            is ChapterCommentsAction.React -> act(
                call = { commentRepository.react(action.commentId, action.emoji) },
                onSuccess = { state, reactions -> state.copy(threads = state.threads.withReactions(reactions)) },
            )
            is ChapterCommentsAction.Vote -> vote(action)
            is ChapterCommentsAction.Composer -> editComposer(action)
            is ChapterCommentsAction.Reveal -> reveal(action.commentId)
            is ChapterCommentsAction.ToggleGifFavorite -> composerStore.toggleGifFavorite(action.gif) { refusal ->
                mutableUiState.update { it.copy(actionError = refusal.toUiText()) }
            }
            is ChapterCommentsAction.OpenUser -> Unit
        }
    }

    private fun editComposer(action: ChapterCommentsAction.Composer) {
        val before = uiState.value

        if (before.isSending) return

        composer.edit(action)

        val next = uiState.value

        when (action) {
            ChapterCommentsAction.CloseComposer -> {
                recovery.stopReading()

                if (before.target is ComposerTarget.Edit) recovery.clear(before.target.slot)
            }

            ChapterCommentsAction.StartNewThread, is ChapterCommentsAction.StartReply,
            is ChapterCommentsAction.StartEdit -> recovery.resume(next.target.slot) { restored ->
                mentions.restore(restored.mentions)
                mutableUiState.update { it.withRecovered(restored) }
            }
            is ChapterCommentsAction.ChangeDraft, is ChapterCommentsAction.PickMention,
            is ChapterCommentsAction.AttachGif, ChapterCommentsAction.RemoveGif ->
                recovery.keep(next.target.slot, CommentDraft(next.draft, mentions.pickedMentions, next.attachedGif))
            else -> Unit
        }
    }

    private fun send() {
        val current = mutableUiState.value

        if (!current.canSend) return

        recovery.stopReading()
        pages.beginSend()
        composer.prepareSend()

        val body = current.draft.trim()
        viewModelScope.launch {
            when (val target = current.target) {
                is ComposerTarget.Edit -> saveEdit(target, body)
                is ComposerTarget.Reply -> publish(body, target, current.attachedGif)
                ComposerTarget.NewThread -> publish(body, null, current.attachedGif)
            }

            pages.finishSend(uiState.value)
        }
    }

    private fun reveal(commentId: Long) {
        if (revealed) return

        revealed = true
        viewModelScope.launch {
            if (loadUntil(commentId)) mutableUiState.update { it.copy(highlightedCommentId = commentId) }
        }
    }

    /**
     * Sees more until the threads hold [commentId], a comment of a long discussion lying far down; false when the
     * discussion ends or fails without it.
     */
    private suspend fun loadUntil(commentId: Long): Boolean {
        var state = uiState.first { !it.isLoading && !it.isLoadingMore }

        while (!state.holds(commentId)) {
            if (state.haltsSearch || state.threads.any { it.id == commentId && it.deleted }) return false

            pages.loadMore(state)
            state = uiState.first { !it.isLoading && !it.isLoadingMore }
        }

        return true
    }

    /** The thumbs answer at once with the predicted votes; the server's answer replaces them, a failure undoes them. */
    private fun vote(action: ChapterCommentsAction.Vote) {
        val before = uiState.value.threads.votesOf(action.commentId)

        before?.let { votes ->
            mutableUiState.update { it.copy(threads = it.threads.withVotes(votes.afterVote(action.value))) }
        }

        act(
            call = { commentRepository.vote(action.commentId, action.value) },
            onSuccess = { state, votes -> state.copy(threads = state.threads.withVotes(votes)) },
            onError = { state -> before?.let { state.copy(threads = state.threads.withVotes(it)) } ?: state },
        )
    }

    /** An action on the list: its failure shows with the list, its success is applied by [onSuccess]. */
    private fun <T> act(
        call: suspend () -> ApiResult<T>,
        onSuccess: (ChapterCommentsUiState, T) -> ChapterCommentsUiState,
        onError: (ChapterCommentsUiState) -> ChapterCommentsUiState = { it },
    ) {
        mutableUiState.update { it.copy(actionError = null) }
        viewModelScope.launch {
            when (val result = call()) {
                is ApiResult.Success -> mutableUiState.update { onSuccess(it, result.data) }
                is ApiResult.Error -> mutableUiState.update {
                    onError(it).copy(actionError = result.toUiText())
                }
            }
        }
    }

    private suspend fun publish(body: String, reply: ComposerTarget.Reply?, gif: GifResponse?) {
        val request = CreateChapterCommentRequest(
            body = body,
            parentId = reply?.toCommentId,
            mentionedUserIds = composer.mentionedUserIds(body),
            gifUrl = gif?.url,
            gifPreviewUrl = gif?.previewUrl,
            gifId = gif?.id?.takeIf { it.isNotBlank() },
            gifWidth = gif?.width,
            gifHeight = gif?.height,
        )

        val current = uiState.value
        val draft = CommentDraft(current.draft, mentions.pickedMentions, gif)
        val result = recovery.send(current.target.slot, request, draft) { key ->
            commentRepository.create(chapterId, request, key)
        }

        when (result) {
            is ApiResult.Success -> {
                composer.published()
                mutableUiState.update { it.withPublished(result.data, reply?.rootId) }
            }

            is ApiResult.Error -> showSendError(result)
        }
    }

    private suspend fun saveEdit(target: ComposerTarget.Edit, body: String) {
        when (val result = commentRepository.update(target.comment.id, body, composer.mentionedUserIds(body))) {
            is ApiResult.Success -> {
                recovery.clear(target.slot)
                composer.published()
                mutableUiState.update { it.withEdited(result.data, target.rootId) }
            }
            is ApiResult.Error -> showSendError(result)
        }
    }

    private fun showSendError(error: ApiResult.Error) {
        mutableUiState.update { it.copy(isSending = false, sendError = error.toUiText()) }
    }

    companion object {
        fun factory(chapterId: Long): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                container.readerDiscussions.create(this) { composer ->
                    ChapterCommentsViewModel(chapterId, container.commentRepository,
                        container.discussionUpdates, composer, container.composer.localDrafts.open())
                }
            }
        }
    }
}

private fun ChapterCommentsUiState.afterDeletion(action: ChapterCommentsAction.Delete, result: ApiResult<Unit>) =
    when (result) {
        is ApiResult.Success -> withDeleted(action.comment.id, action.rootId)
        is ApiResult.Error -> copy(actionError = result.toUiText())
    }

private val ChapterCommentsUiState.haltsSearch: Boolean
    get() = endReached || isSending || error != null || actionError != null
