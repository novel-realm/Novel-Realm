package com.novelrealm.mobile.feature.reader.passage.social

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.ChapterAnchors
import com.novelrealm.mobile.core.data.comments.discussion.ANY_BLOCK
import com.novelrealm.mobile.core.data.comments.discussion.Discussion
import com.novelrealm.mobile.core.data.comments.discussion.DiscussionHost
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.data.passage.EmojiGesture
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PassageSocialViewModel internal constructor(
    private val chapterId: Long,
    private val passageRepository: PassageRepository,
    updates: DiscussionUpdatesRepository,
    composerStore: DiscussionComposerStore,
    private val anchorRepository: AnchorRepository,
    folder: DraftFolder? = null,
) : ViewModel() {

    /** The hashes of the paragraphs, which the reader computes before it shows the community and holds meanwhile. */
    private val anchors: ChapterAnchors? get() = anchorRepository.cached(chapterId)

    private val mutableUiState =
        MutableStateFlow(PassageSocialUiState().withActivity(passageRepository.activities.cached(chapterId), anchors))
    val uiState: StateFlow<PassageSocialUiState> = mutableUiState.asStateFlow()

    private var activityRequest: Job? = null
    private val source = PassageCommentSource(chapterId, passageRepository, updates, composerStore,
        { uiState.value }, { anchors })
    private val host = DiscussionHost(viewModelScope, mutableUiState.subscriptionCount, { uiState.value.discussion }) {
        change -> mutableUiState.update { it.copy(discussion = change(it.discussion)) }
    }

    private val discussion = Discussion(source, host, composerStore, folder)

    init {
        addCloseable { passageRepository.activities.keep(chapterId, mutableUiState.value.chapterActivity()) }

        if (chapterId > 0) {
            loadActivity()
            discussion.follow { changed ->
                loadActivity()
                ANY_BLOCK in changed || uiState.value.threadBlock in changed
            }
        }
    }

    fun onAction(action: PassageSocialAction) {
        when (action) {
            is PassageSocialAction.ReactToBlock -> reactToBlock(action.blockIndex, action.emoji)
            PassageSocialAction.ReactionErrorShown -> mutableUiState.update { it.copy(reactionError = null) }
            PassageSocialAction.CelebrationShown -> mutableUiState.update { it.copy(celebration = null) }
            is PassageSocialAction.OpenThread -> openThread(action)
            PassageSocialAction.CloseThread -> {
                discussion.close()
                mutableUiState.update { it.copy(threadBlock = null, moved = null, landed = null) }
            }
            is PassageSocialAction.Comment -> discussion.onAction(action.action)
            PassageSocialAction.QuoteThreadBlock -> Unit
        }
    }

    /** A failure stays silent; the open thread is read again when the marks place other passages on its paragraph. */
    private fun loadActivity() {
        activityRequest?.cancel()
        activityRequest = viewModelScope.launch {
            val chapterActivity = passageRepository.activity(chapterId).dataOrNull() ?: return@launch
            ensureActive()

            val before = mutableUiState.value

            // The server may already count the new comment while its send still awaits confirmation.
            if (before.discussion.isSending) return@launch discussion.refresh()

            mutableUiState.update { it.withActivity(chapterActivity, anchors) }

            if (before.threadReplacedIn(uiState.value, anchors) != null) discussion.reload()
        }
    }

    /** The emoji the member put on passages placed on the paragraph is removed by the anchors they were stored with. */
    private fun reactToBlock(blockIndex: Int, emoji: String) {
        val current = uiState.value
        val targets = current.reactionAnchors(blockIndex, emoji, anchors)
        val gesture = EmojiGesture(emoji, active = emoji !in current.activity[blockIndex]?.myReactions.orEmpty())

        viewModelScope.launch {
            val results = withContext(NonCancellable) {
                passageRepository.react(chapterId, blockIndex, gesture, targets)
            }

            mutableUiState.update { it.afterReactions(blockIndex, emoji, results) }
        }
    }

    private fun openThread(action: PassageSocialAction.OpenThread) {
        val block = action.blockIndex
        mutableUiState.update { it.copy(threadBlock = block, moved = action.moved, landed = action.landed) }

        val field = passageField(block, anchors.anchorOf(block)?.textHash, ::loadActivity) { delta ->
            mutableUiState.update { it.withCount(block, delta) }

            if (activityRequest?.isActive == true) loadActivity()

            if (delta < 0 && uiState.value.threadBlock == block) discussion.reload()
        }

        discussion.open(field, action.highlight)
    }

    companion object {
        fun factory(chapterId: Long): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                container.discussionStores.create(this) { composer ->
                    PassageSocialViewModel(chapterId, container.passageRepository,
                        container.discussionUpdates, composer, container.anchorRepository,
                        container.composer.localDrafts.open())
                }
            }
        }
    }
}
