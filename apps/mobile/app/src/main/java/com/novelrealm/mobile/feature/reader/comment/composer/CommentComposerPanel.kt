package com.novelrealm.mobile.feature.reader.comment.composer

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionComposerSheet
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionEvents
import com.novelrealm.mobile.core.ui.composer.ConfirmSent
import com.novelrealm.mobile.core.ui.discussion.CommentArrivals
import com.novelrealm.mobile.core.ui.noticequeue.removalNotices
import com.novelrealm.mobile.feature.reader.comment.discussion.ChapterCommentsViewModel
import com.novelrealm.mobile.feature.reader.comment.discussion.commentsKey
import com.novelrealm.mobile.feature.reader.comment.discussion.dispatch
import com.novelrealm.mobile.feature.reader.page.CoverPageEffect
import com.novelrealm.mobile.feature.reader.page.ReaderScreenState
import com.novelrealm.mobile.feature.reader.page.discussionShown

@Composable
internal fun BoxScope.CommentComposerPanel(screen: ReaderScreenState, viewModel: ChapterCommentsViewModel = viewModel(
    key = commentsKey(screen.chapterId),
    factory = ChapterCommentsViewModel.factory(screen.chapterId),
)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ConfirmSent(state.isSending, state.highlightedCommentId)
    CoverPageEffect(covering = state.composerOpen, chrome = screen.chrome)

    val inset = if (screen.chrome.barsVisible && !screen.chrome.pageCovered) NrSize.bar else NrSpace.sm
    val notice = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = inset)

    // Read in a derived state, the scroll recomposes this panel only when the discussion enters or leaves the screen.
    val visible by remember(screen) { derivedStateOf { screen.page.discussionShown(screen.discussionTop) } }

    if (state.removals.isNotEmpty() || state.actionError != null) {
        NrSnackbarHost(removalNotices(state.removals, state.actionError,
            { viewModel.dispatch(DiscussionAction.ActionErrorShown) }) { id, undo ->
            viewModel.dispatch(DiscussionAction.FinishRemoval(id, undo))
        }, notice)
    } else if (state.arrivals.isNotEmpty() && !screen.chrome.pageCovered && visible) {
        CommentArrivals(state.arrivals.size, { viewModel.dispatch(DiscussionAction.ShowArrivals) }, notice)
    }

    if (state.composerOpen) {
        DiscussionComposerSheet(state, DiscussionEvents(screen.palette, viewModel::dispatch))
    }
}
