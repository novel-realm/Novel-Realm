package com.novelrealm.mobile.feature.reader.comment.discussion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionEvents
import com.novelrealm.mobile.core.ui.comment.list.DiscussionLayout
import com.novelrealm.mobile.core.ui.comment.list.DiscussionPanel
import com.novelrealm.mobile.core.ui.comment.thread.CommentThreadStyle
import com.novelrealm.mobile.core.ui.discussion.DiscussionPaperTheme
import com.novelrealm.mobile.feature.reader.chapter.NO_COMMENT
import com.novelrealm.mobile.feature.reader.page.ReaderScreenState
import com.novelrealm.mobile.feature.reader.style.ReaderStyle

@Composable
internal fun ChapterCommentsPanel(
    screen: ReaderScreenState,
    style: ReaderStyle,
    onOpenUser: (Long) -> Unit,
    viewModel: ChapterCommentsViewModel = viewModel(
        key = commentsKey(screen.chapterId),
        factory = ChapterCommentsViewModel.factory(screen.chapterId),
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val revealedId = screen.focus.discussionComment

    SideEffect(revealedId) {
        if (revealedId != NO_COMMENT) viewModel.dispatch(DiscussionAction.Reveal(revealedId))
    }

    DiscussionPaperTheme(style.foreground, style.appearance) {
        val layout = DiscussionLayout.Inline(CommentThreadStyle(style.foreground, NrSpace.none))

        DiscussionPanel(uiState.withPendingRemovals(), layout, DiscussionEvents(screen.palette) { action ->
            if (action is DiscussionAction.OpenUser) onOpenUser(action.userId) else viewModel.dispatch(action)
        })
    }
}

/** The key of the discussion of a chapter: its section in the page and its composer share one ViewModel. */
internal fun commentsKey(chapterId: Long): String = "comments-$chapterId"
