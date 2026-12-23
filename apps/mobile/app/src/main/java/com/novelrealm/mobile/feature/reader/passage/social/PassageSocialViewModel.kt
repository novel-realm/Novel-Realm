package com.novelrealm.mobile.feature.reader.passage.social

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.CreatePassageCommentRequest
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.client.model.SourceKind
import com.novelrealm.mobile.core.data.account.MentionPlace
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.ChapterAnchors
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.data.passage.EmojiGesture
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.ui.comment.actions.afterVote
import com.novelrealm.mobile.core.ui.discussion.COMMENT_REMOVED
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.gif.GifFavoriteSet
import com.novelrealm.mobile.core.ui.mentionpicker.MentionAutocomplete
import com.novelrealm.mobile.core.ui.noticequeue.DeferredCommits
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGesture
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGestures
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.reader.comment.composer.commentDrafts
import com.novelrealm.mobile.feature.reader.live.ANY_BLOCK
import com.novelrealm.mobile.feature.reader.live.followDiscussion
import com.novelrealm.mobile.feature.reader.live.onReturn
import com.novelrealm.mobile.feature.reader.passage.composer.PassageDrafts
import com.novelrealm.mobile.feature.reader.passage.composer.passageSlot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The reactions and comments attached to the passages of the open chapter, and the composer of the open thread.
 *
 * The counts of every block arrive in one request, sent as the text shows, and those kept in memory show meanwhile; a
 * thread is requested only when the reader unfolds it. An emoji waits for the server: guessing locally would replay its
 * rules, such as touching the same emoji again removing it, and a disagreement would make the emoji blink under the
 * finger. A vote has no such rule to guess, and shows at once. What other readers change arrives live while the chapter
 * is shown. The hashes of the paragraphs, computed by the reader, place the marks and anchor what is written.
 */
class PassageSocialViewModel internal constructor(
    private val chapterId: Long,
    private val passageRepository: PassageRepository,
    private val updates: DiscussionUpdatesRepository,
    private val composerStore: DiscussionComposerStore,
    private val anchorRepository: AnchorRepository,
    folder: DraftFolder? = null,
) : ViewModel() {

    /** The hashes of the paragraphs, which the reader computes before it shows the community and holds meanwhile. */
    private val anchors: ChapterAnchors? get() = anchorRepository.cached(chapterId)

    private val mutableUiState =
        MutableStateFlow(PassageSocialUiState().withActivity(passageRepository.activities.cached(chapterId), anchors))
    val uiState: StateFlow<PassageSocialUiState> = mutableUiState.asStateFlow()

    private val removals = DeferredCommits<Long>(viewModelScope) { pending ->
        mutableUiState.update { it.copy(removals = pending) }
    }

    private val votes = ImmediateGestures<Long>(viewModelScope)

    private val mentions = MentionAutocomplete<MentionPlace>(
        suggestions = composerStore::mentionSuggestions,
        scope = viewModelScope,
        place = { mutableUiState.value.mentionPlace(chapterId, anchors) },
    ) { mentions -> mutableUiState.update { it.copy(mentions = mentions) } }

    private var threadRequest = 0L
    private var activityRequest = 0L
    private val sendingBlocks = mutableSetOf<Int>()
    private val recovery = commentDrafts(folder, chapterId, viewModelScope,
        CreatePassageCommentRequest.serializer())
    private val drafts = PassageDrafts(uiState, mentions, mutableUiState::update, recovery) {
        viewModelScope.launch {
            val available = composerStore.gifsAvailable()
            mutableUiState.update { it.copy(gifAvailable = available) }
        }
    }

    private var refreshAfterSend = false

    init {
        // The memory keeps what the reader changed, for the next opening of the chapter to draw it at once.
        addCloseable { passageRepository.activities.keep(chapterId, mutableUiState.value.chapterActivity()) }

        if (chapterId > 0) {
            loadActivity()
            viewModelScope.followDiscussion(
                changes = updates.changes(chapterId),
                kind = SourceKind.PASSAGE_COMMENT,
                watchers = mutableUiState.subscriptionCount,
                onChanged = ::refreshPassages,
            )

            viewModelScope.onReturn(mutableUiState.subscriptionCount) { drafts.catchUp(anchors) }
            viewModelScope.launch { recovery.clearsElsewhere.collect { drafts.catchUp(anchors) } }
        }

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

    fun onAction(action: PassageSocialAction) {
        when (action) {
            is PassageSocialAction.Seen -> viewModelScope.launch {
                updates.markSeen(SourceKind.PASSAGE_COMMENT, action.commentId)
            }
            is PassageSocialAction.ReactToBlock -> reactToBlock(action.blockIndex, action.emoji)
            is PassageSocialAction.Notice -> mutableUiState.update { it.afterNotice(action) }
            is PassageSocialAction.OpenThread -> openThread(action)
            PassageSocialAction.CloseThread -> {
                threadRequest++
                drafts.close(anchors)
            }
            PassageSocialAction.Send -> send()
            is PassageSocialAction.FinishRemoval -> removals.resolve(action.noticeId, action.undo)
            is PassageSocialAction.Delete -> delete(action.comment)
            is PassageSocialAction.ReactToComment -> act(
                call = { passageRepository.reactToComment(action.annotationId, action.emoji,
                    uiState.value.thread.wants(action)) },
                onSuccess = { state, reactions -> state.copy(thread = state.thread.withReactions(reactions)) },
            )
            is PassageSocialAction.VoteComment -> vote(action)
            is PassageSocialAction.Draft -> drafts.edit(action, anchors)
            is PassageSocialAction.ToggleGifFavorite -> composerStore.toggleGifFavorite(action.gif) { refusal ->
                mutableUiState.update { it.copy(error = refusal.toUiText()) }
            }
            PassageSocialAction.QuoteThreadBlock, is PassageSocialAction.OpenUser -> Unit
        }
    }

    /** A failure stays silent; the open thread is read again when the marks place other passages on its paragraph. */
    private fun loadActivity() {
        val request = ++activityRequest
        viewModelScope.launch {
            val result = passageRepository.activity(chapterId)
            val chapterActivity = result.dataOrNull()?.takeIf { request == activityRequest } ?: return@launch
            val before = mutableUiState.value

            mutableUiState.update { it.withActivity(chapterActivity, anchors) }
            before.threadReplacedIn(uiState.value, anchors)?.let { readThread(it) }
        }
    }

    /** The marks of every block come in one request; the open thread is refetched only when its block changed. */
    private fun refreshPassages(blocks: Set<Int?>) {
        val openBlock = mutableUiState.value.threadBlock

        if (sendingBlocks.isNotEmpty()) {
            refreshAfterSend = true

            return
        }

        loadActivity()

        if (openBlock != null && (ANY_BLOCK in blocks || openBlock in blocks)) readThread(openBlock)
    }

    /** The emoji the member put on passages placed on the paragraph is removed by the anchors they were stored with. */
    private fun reactToBlock(blockIndex: Int, emoji: String) {
        val current = uiState.value
        val targets = current.reactionAnchors(blockIndex, emoji, anchors)
        val gesture = EmojiGesture(emoji, active = emoji !in current.activity[blockIndex]?.myReactions.orEmpty())

        viewModelScope.launch {
            val results = passageRepository.react(chapterId, blockIndex, gesture, targets)

            mutableUiState.update { it.afterReactions(blockIndex, emoji, results) }
        }
    }

    private fun openThread(action: PassageSocialAction.OpenThread) {
        drafts.open(action.blockIndex, action.blockIndex in sendingBlocks, action.moved, anchors)

        mutableUiState.update {
            it.copy(landed = action.landed, highlightedCommentId = action.highlight ?: it.highlightedCommentId)
        }

        readThread(action.blockIndex)
    }

    private fun send() {
        val current = mutableUiState.value
        val blockIndex = current.threadBlock ?: return

        if (!current.canSend || !sendingBlocks.add(blockIndex)) return

        val request = drafts.beginSend(blockIndex, anchors)
        val draft = current.toCommentDraft(mentions.pickedMentions)
        threadRequest++
        activityRequest++

        viewModelScope.launch {
            val slot = passageSlot(blockIndex, request.textHash, request.parentId)
            val retry = recovery.isRetry(slot, request)
            val result = recovery.send(slot, request, draft) { key ->
                passageRepository.comment(chapterId, request, key)
            }

            sendingBlocks.remove(blockIndex)

            drafts.finishSend(result, request)

            if (retry && result is ApiResult.Success && !refreshAfterSend) loadActivity()

            refreshAfterPosting()
        }
    }

    private fun refreshAfterPosting() {
        if (refreshAfterSend) {
            refreshAfterSend = false
            refreshPassages(setOf(ANY_BLOCK))
        }
    }

    private fun delete(comment: PassageCommentResponse) {
        val blockIndex = mutableUiState.value.threadBlock ?: return

        removals.stage(comment.id, COMMENT_REMOVED) {
            when (val result = passageRepository.delete(comment.id)) {
                is ApiResult.Success -> {
                    mutableUiState.update { it.withDeleted(blockIndex, comment.id) }

                    if (mutableUiState.value.threadBlock == blockIndex) readThread(blockIndex)
                }

                is ApiResult.Error -> mutableUiState.update { it.copy(error = result.toUiText()) }
            }
        }
    }

    /** The thumbs answer at once with the predicted votes; the server's answer replaces them, a failure undoes them. */
    private fun vote(action: PassageSocialAction.VoteComment) {
        val before = uiState.value.thread.votesOf(action.annotationId) ?: return

        votes.run(before.commentId, ImmediateGesture(
            show = { mutableUiState.update { it.voted(before.afterVote(action.value)).copy(error = null) } },
            undo = { refusal -> mutableUiState.update { it.voted(before).copy(error = refusal.toUiText()) } },
            send = { passageRepository.voteComment(before.commentId, action.value, before.myVote != action.value) },
        )) { confirmed -> mutableUiState.update { it.voted(confirmed) } }
    }

    /** An action in the open thread: its failure shows in the sheet, its success is applied by [onSuccess]. */
    private fun <T> act(
        call: suspend () -> ApiResult<T>,
        onSuccess: (PassageSocialUiState, T) -> PassageSocialUiState,
    ) {
        mutableUiState.update { it.copy(error = null) }
        viewModelScope.launch {
            when (val result = call()) {
                is ApiResult.Success -> mutableUiState.update { onSuccess(it, result.data) }
                is ApiResult.Error -> mutableUiState.update { it.copy(error = result.toUiText()) }
            }
        }
    }

    private fun readThread(blockIndex: Int) {
        val request = ++threadRequest
        viewModelScope.launch {
            val threadAnchors = uiState.value.threadAnchors(blockIndex, anchors)
            val result = passageRepository.thread(chapterId, blockIndex, threadAnchors)

            if (request != threadRequest || mutableUiState.value.threadBlock != blockIndex) return@launch

            mutableUiState.update { it.afterLoad(result) }
        }
    }

    companion object {
        fun factory(chapterId: Long): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                container.readerDiscussions.create(this) { composer ->
                    PassageSocialViewModel(chapterId, container.passageRepository,
                        container.discussionUpdates, composer, container.anchorRepository,
                        container.composer.localDrafts.open())
                }
            }
        }
    }
}
