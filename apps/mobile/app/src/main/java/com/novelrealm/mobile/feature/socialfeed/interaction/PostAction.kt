package com.novelrealm.mobile.feature.socialfeed.interaction

import com.novelrealm.client.model.ReportReason
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction

sealed interface PostAction {
    data class Read(val id: Long, val reveal: Boolean) : PostAction

    data object Refresh : PostAction
    data object Poll : PostAction
    data object Unveil : PostAction
    data class Comment(val action: DiscussionAction) : PostAction
    data class React(val post: SocialPostResponse, val reveal: Boolean) : PostAction
    data class Moderate(val post: SocialPostResponse, val command: PostModeration,
        val reason: ReportReason? = null) : PostAction

    /** Deletes the post once its « Annuler » ends, or once the page is gone. */
    data class Withdraw(val post: SocialPostResponse) : PostAction

    /** The notice of the deletion ended, with « Annuler » when [undo]. */
    data class ResolveWithdrawal(val noticeId: String, val undo: Boolean) : PostAction
    data object ClearError : PostAction
    data object ClearNotice : PostAction
}

enum class PostModeration { Pin, Report, Mute, Block, Hide, Delete }
