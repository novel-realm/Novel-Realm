package com.novelrealm.mobile.core.ui.comment.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.novelrealm.client.model.Target
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetPresence
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.comment.discussion.CommentOrder
import com.novelrealm.mobile.core.ui.comment.discussion.ComposerTarget
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionEditor
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionEvents
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionPrompt
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.core.ui.comment.discussion.replyIn
import com.novelrealm.mobile.core.ui.comment.reaction.ReactorsSheet
import com.novelrealm.mobile.core.ui.comment.reaction.ReactorsSheetActions
import com.novelrealm.mobile.core.ui.comment.thread.CommentThreadActions
import com.novelrealm.mobile.core.ui.comment.thread.ThreadFeedback
import com.novelrealm.mobile.core.ui.discussion.DiscussionError
import com.novelrealm.mobile.core.ui.discussion.MissingCommentNotice
import com.novelrealm.mobile.core.ui.discussion.PendingComment
import com.novelrealm.mobile.core.ui.discussion.pendingComment
import com.novelrealm.mobile.core.ui.discussion.visibleDiscussion
import com.novelrealm.mobile.core.ui.gif.GifFavoriteHearts
import com.novelrealm.mobile.core.ui.noticequeue.removalNotices

@Composable
internal fun DiscussionPanel(state: DiscussionUiState, layout: DiscussionLayout, events: DiscussionEvents,
    modifier: Modifier = Modifier) {
    val post = state.pendingPost()
    val shown = remember(state.threads, state.arrivals, post, state.order) {
        visibleDiscussion(state.threads, state.arrivals, post, newestFirst = state.order == CommentOrder.Newest)
    }

    val actions = remember(state.gifFavorites, state.replyCounts, state.kind, state.input, events) {
        state.threadActions(events)
    }

    val rows = DiscussionRows(state, shown, events.send, actions)
    val gap = if (layout is DiscussionLayout.Inline) NrSpace.sm else NrSpace.none

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        when (layout) {
            is DiscussionLayout.Inline -> {
                DiscussionHeading(state, events.send)
                DiscussionPrompt(state, events)

                if (state.commentMissing) MissingCommentNotice()

                InlineRows(rows, layout.style)
            }
            is DiscussionLayout.Viewport -> {
                layout.pinned()

                ScrollingRows(rows, layout, Modifier.weight(1f))
                DiscussionFooter(state, events, layout.height)
            }
        }
    }

    val reactors = state.reactorsId?.takeIf { actions.feedback is ThreadFeedback.Reading }?.let { it to state.reactors }

    NrSheetPresence(reactors, { events.send(DiscussionAction.Reactors(null)) }) { (id, details), exit ->
        ReactorsSheet(details, ReactorsSheetActions(
            onOpenUser = { user -> exit.close(); events.send(DiscussionAction.OpenUser(user)) },
            onRetry = { events.send(DiscussionAction.Reactors(id)) },
            exit = exit,
        ))
    }
}

@Composable
private fun DiscussionFooter(state: DiscussionUiState, events: DiscussionEvents, height: Dp) {
    Column {
        val dismiss = { events.send(DiscussionAction.ActionErrorShown) }

        NrSnackbarHost(removalNotices(state.removals, state.actionError, dismiss) { id, undo ->
            events.send(DiscussionAction.FinishRemoval(id, undo))
        })

        state.sendError?.let { DiscussionError(it.resolve(), Modifier.padding(horizontal = NrSpace.lg)) }

        if (!state.isSending && state.input != null) {
            if (state.composerOpen) DiscussionEditor(state, events, height)
            else DiscussionPrompt(state, events, Modifier.padding(horizontal = NrSpace.lg, vertical = NrSpace.sm))
        }
    }
}

private fun DiscussionUiState.pendingPost(): PendingComment? {
    if (!isSending) return null

    val message = pendingComment(draft, AvatarIdentity(myUserId, myPseudo, myAvatarUrl), attachedGif, spoiler)

    return when (val at = target) {
        ComposerTarget.NewThread -> PendingComment(null, message)
        is ComposerTarget.Reply -> PendingComment(at.rootId, message)
        is ComposerTarget.Edit -> PendingComment(at.rootId, at.comment.copy(body = draft, spoiler = spoiler,
            sending = true))
    }
}

private fun DiscussionUiState.threadActions(events: DiscussionEvents): CommentThreadActions {
    val send = events.send

    val feedback = if (kind == Target.REPLY) ThreadFeedback.Hearts(events.onShowLikes) else ThreadFeedback.Reading(
        palette = events.palette,
        onToggle = { id, emoji -> send(DiscussionAction.React(id, emoji)) },
        onShowReactions = { send(DiscussionAction.Reactors(it)) },
    )

    return CommentThreadActions(
        onReply = { target, root -> send(target.replyIn(root.id)) },
        onDelete = { comment, _ -> send(DiscussionAction.Delete(comment.id)) },
        onOpenUser = { send(DiscussionAction.OpenUser(it)) },
        onSeen = { send(DiscussionAction.Seen(it)) },
        onEdit = if (input != null) ({ comment, root ->
            send(DiscussionAction.StartEdit(comment, root.id.takeUnless { it == comment.id }))
        }) else null,
        feedback = feedback,
        onVote = { comment, _, value -> send(DiscussionAction.Vote(comment.id, value, comment.myVote != value)) },
        onHighlightShown = { send(DiscussionAction.HighlightShown) },
        gifFavorites = GifFavoriteHearts(gifFavorites) { send(DiscussionAction.ToggleGifFavorite(it)) },
        reportKind = kind,
        replyCounts = replyCounts,
        onShowReplies = { id, shown -> send(DiscussionAction.ShowReplies(id, shown)) },
    )
}
