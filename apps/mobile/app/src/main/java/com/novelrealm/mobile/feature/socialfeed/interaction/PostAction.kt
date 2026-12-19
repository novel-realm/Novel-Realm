package com.novelrealm.mobile.feature.socialfeed.interaction

import com.novelrealm.client.model.ReportReason
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.client.model.SocialReplyResponse

sealed interface PostAction {
    data class Read(val id: Long, val reveal: Boolean) : PostAction
    data class React(val post: SocialPostResponse, val reveal: Boolean) : PostAction
    data class Replies(val id: Long, val reveal: Boolean, val cursor: String?) : PostAction
    data class Reply(val id: Long, val reveal: Boolean, val body: String) : PostAction
    data class Moderate(val post: SocialPostResponse, val command: PostModeration,
        val reason: ReportReason? = null) : PostAction
    data class ReportReply(val postId: Long, val reply: SocialReplyResponse, val reason: ReportReason) : PostAction

    /** A reply leaves the list at once; it reaches the server once its « Annuler » ends, or once the page is gone. */
    data class RemoveReply(val reply: SocialReplyResponse) : PostAction

    /** The notice of a reply's removal ended, with « Annuler » when [undo]. */
    data class ReplyRemoval(val noticeId: String, val undo: Boolean) : PostAction

    /** Deletes the post once its « Annuler » ends, or once the page is gone. */
    data class Withdraw(val post: SocialPostResponse) : PostAction

    /** The notice of the deletion ended, with « Annuler » when [undo]. */
    data class ResolveWithdrawal(val noticeId: String, val undo: Boolean) : PostAction
    data object ClearError : PostAction
    data object ClearNotice : PostAction
}

enum class PostModeration { Report, Mute, Block, Hide, Delete }
