package com.novelrealm.mobile.feature.reader.comment.discussion

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.comments.discussion.Discussion
import com.novelrealm.mobile.core.data.comments.discussion.DiscussionHost
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.data.discussion.CommentRepository
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class ChapterCommentsViewModel internal constructor(
    chapterId: Long,
    commentRepository: CommentRepository,
    updates: DiscussionUpdatesRepository,
    composerStore: DiscussionComposerStore,
    drafts: DraftFolder? = null,
) : ViewModel() {
    private val state = MutableStateFlow(DiscussionUiState())
    val uiState: StateFlow<DiscussionUiState> = state.asStateFlow()
    private val source = ChapterCommentSource(chapterId, commentRepository, updates, composerStore)
    private val host = DiscussionHost(viewModelScope, state.subscriptionCount, { state.value }, state::update)
    private val discussion = Discussion(source, host, composerStore, drafts)

    init {
        if (chapterId > 0) {
            discussion.open()
            discussion.follow()
        }

        discussion.refreshGifs()
    }

    fun onAction(action: ChapterCommentsAction) = discussion.onAction(action.comment)

    companion object {
        fun factory(chapterId: Long): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                container.discussionStores.create(this) { composer ->
                    ChapterCommentsViewModel(chapterId, container.commentRepository,
                        container.discussionUpdates, composer, container.composer.localDrafts.open())
                }
            }
        }
    }
}
