package com.novelrealm.mobile.feature.reader.passage.thread

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeleton
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonPattern
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.comment.thread.CommentThread
import com.novelrealm.mobile.core.ui.comment.thread.CommentThreadActions
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.comment.thread.containsComment
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.core.ui.discussion.CommentArrivals
import com.novelrealm.mobile.core.ui.discussion.DiscussionError
import com.novelrealm.mobile.core.ui.discussion.PendingComment
import com.novelrealm.mobile.core.ui.discussion.pendingComment
import com.novelrealm.mobile.core.ui.discussion.rememberHighlighted
import com.novelrealm.mobile.core.ui.discussion.rememberThreads
import com.novelrealm.mobile.core.ui.discussion.visibleDiscussion
import com.novelrealm.mobile.core.ui.gif.GifFavoriteHearts
import com.novelrealm.mobile.core.ui.gif.GifFavoriteSet
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialAction
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialUiState
import com.novelrealm.mobile.feature.reader.reaction.ReactionPalettePanel
import com.novelrealm.mobile.feature.reader.reactors.ReactorsPanel

private const val EMPTY_AREA = 0.7f

@Composable
internal fun ThreadCommentList(uiState: PassageSocialUiState, onAction: (PassageSocialAction) -> Unit,
    modifier: Modifier = Modifier) {
    val roots = rememberThreads(uiState.thread) { it.toThreadComment() }
    val post = uiState.pendingPost()
    // The draft shares this state: each key typed would otherwise give every thread a new instance, and recompose it.
    val shown = remember(roots, uiState.arrivals, post) {
        visibleDiscussion(roots, uiState.arrivals, post, newestFirst = false)
    }

    val byId = remember(uiState.thread) { uiState.thread.flatMap { listOf(it) + it.replies }.associateBy { it.id } }

    val list = rememberLazyListState()
    val focus = uiState.highlightedCommentId
    // The highlighted comment may arrive before its thread, as when the reader opens on it: the row is reached once
    // the thread shows it.
    val focusIndex = focus?.let { id -> shown.indexOfFirst { root -> root.containsComment(id) } } ?: -1
    LaunchedEffect(focusIndex) {
        if (focusIndex >= 0 && list.layoutInfo.visibleItemsInfo.none { it.index == focusIndex }) {
            list.scrollToItem(focusIndex)
        }
    }

    ReactionPalettePanel(content = { palette ->
        val favorites = uiState.gifFavorites
        val bound = remember(byId, favorites, onAction) { threadActions(byId, favorites, onAction) }

        ReactorsPanel(passage = true, onOpenUser = bound.onOpenUser, content = { showReactions ->
            val actions = remember(bound, palette, showReactions) {
                bound.copy(palette = palette, onShowReactions = showReactions)
            }

            ThreadRows(ThreadRowsContent(uiState, shown, actions), list, onAction, modifier)
        })
    })
}

private data class ThreadRowsContent(
    val uiState: PassageSocialUiState,
    val shown: List<ThreadComment>,
    val actions: CommentThreadActions,
)

@Composable
private fun ThreadRows(content: ThreadRowsContent, list: LazyListState, onAction: (PassageSocialAction) -> Unit,
    modifier: Modifier = Modifier) {
    val (uiState, shown, actions) = content

    Box(modifier.fillMaxWidth()) {
        LazyColumn(state = list) {
            when {
                uiState.threadLoading -> item { NrSkeleton(NrSkeletonPattern.Row) }
                uiState.threadLoadFailed -> item {
                    DiscussionError(uiState.error?.resolve().orEmpty(), Modifier.padding(NrSpace.lg),
                        onRetry = { uiState.threadBlock?.let {
                            onAction(PassageSocialAction.OpenThread(it, moved = uiState.moved, landed = uiState.landed))
                        } })
                }
                shown.isEmpty() && uiState.arrivals.isEmpty() -> item {
                    EmptyScreen(stringResource(R.string.reader_comment_empty), Modifier.fillParentMaxHeight(EMPTY_AREA))
                }
                else -> items(shown, key = { it.id }) { root ->
                    CommentThread(rememberHighlighted(root, uiState.highlightedCommentId), actions)
                }
            }
        }

        CommentArrivals(uiState.arrivals.size, { onAction(PassageSocialAction.ShowArrivals) },
            Modifier.align(Alignment.TopCenter), below = true)
    }
}

private fun PassageSocialUiState.pendingPost(): PendingComment? {
    if (!isSending || threadBlock != draftBlock) return null

    val parent = replyTo?.id
    val root = parent?.let { id ->
        thread.firstOrNull { it.id == id || it.replies.any { reply -> reply.id == id } }?.id
    }

    val author = AvatarIdentity(myUserId, myPseudo, myAvatarUrl)

    return PendingComment(root, pendingComment(draft, author, attachedGif, spoiler))
}

private fun threadActions(byId: Map<Long, PassageCommentResponse>, gifFavorites: GifFavoriteSet,
    onAction: (PassageSocialAction) -> Unit) =
    CommentThreadActions(
        onReply = { target, _ -> byId[target.id]?.let { onAction(PassageSocialAction.StartReply(it)) } },
        onDelete = { comment, _ -> byId[comment.id]?.let { onAction(PassageSocialAction.Delete(it)) } },
        onOpenUser = { onAction(PassageSocialAction.OpenUser(it)) },
        onSeen = { onAction(PassageSocialAction.Seen(it)) },
        onToggleReaction = { comment, _, emoji -> onAction(PassageSocialAction.ReactToComment(comment.id, emoji)) },
        onVote = { comment, _, value -> onAction(PassageSocialAction.VoteComment(comment.id, value)) },
        onHighlightShown = { onAction(PassageSocialAction.HighlightShown) },
        gifFavorites = GifFavoriteHearts(gifFavorites) { gif -> onAction(PassageSocialAction.ToggleGifFavorite(gif)) },
    )
