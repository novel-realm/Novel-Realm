package com.novelrealm.mobile.feature.reader.comment.discussion

import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction

sealed interface ChapterCommentsAction {
    val comment: DiscussionAction

    data class Comment(override val comment: DiscussionAction) : ChapterCommentsAction
}

internal fun ChapterCommentsViewModel.dispatch(action: DiscussionAction) =
    onAction(ChapterCommentsAction.Comment(action))
