package com.novelrealm.mobile.core.data.publication

import com.novelrealm.client.api.MemberSafetyApi
import com.novelrealm.client.api.PostConversationApi
import com.novelrealm.client.api.PostModerationApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.api.SocialPublicationApi
import com.novelrealm.client.model.CreateSocialPostRequest
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.client.model.SocialReplyRequest
import com.novelrealm.client.model.SocialReportRequest
import com.novelrealm.client.model.ReportReason
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.safeApiCall
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_GONE
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class SocialPublicationRepository(
    private val socialFeed: SocialFeedApi,
    private val postConversation: PostConversationApi,
    private val socialPublication: SocialPublicationApi,
    private val memberSafety: MemberSafetyApi,
    private val moderation: PostModerationApi,
) {
    private val mutableChanges = MutableSharedFlow<PostChange>(extraBufferCapacity = CHANGES_BUFFER)

    /** Post changes across all tabs and the detail page, as the server confirmed them. */
    val changes: SharedFlow<PostChange> = mutableChanges.asSharedFlow()

    fun announce(change: PostChange) {
        mutableChanges.tryEmit(change)
    }

    suspend fun socialPost(id: Long, reveal: Boolean) = safeApiCall {
        if (reveal) socialFeed.reveal(id) else socialFeed.post(id)
    }

    suspend fun postReaction(id: Long, remove: Boolean, reveal: Boolean) = safeApiCall {
        if (remove) postConversation.removeReaction(id) else postConversation.react(id, reveal)
    }.also { result ->
        if (result is ApiResult.Success) {
            announce(PostChange.Reacted(id, result.data.reacted, result.data.reactionCount))
        }
    }

    suspend fun postReplies(id: Long, reveal: Boolean, cursor: String?) = safeApiCall {
        postConversation.replies(id, reveal, cursor)
    }

    suspend fun replyToPost(id: Long, reveal: Boolean, body: String, key: String) = safeApiCall {
        postConversation.reply(id, SocialReplyRequest(body.trim()), reveal = reveal, idempotencyKey = key)
    }

    suspend fun reportPost(post: SocialPostResponse, reason: ReportReason) = safeApiCall {
        memberSafety.reportPost(post.id, SocialReportRequest(reasonCode = reason))
    }.also { result ->
        if (result is ApiResult.Success) mutableChanges.emit(PostChange.Visibility(post, true))
    }

    suspend fun reportReply(id: Long, reason: ReportReason, replyId: Long) = safeApiCall {
        memberSafety.reportReply(id, replyId, SocialReportRequest(reasonCode = reason))
    }

    suspend fun removeReply(id: Long, replyId: Long) = safeApiCall { postConversation.removeReply(id, replyId) }

    /** « Masquer »: the post leaves the member's Fil, or comes back when [hidden] is false. */
    suspend fun hidePost(post: SocialPostResponse, hidden: Boolean) = safeApiCall {
        if (hidden) moderation.hide(post.id) else moderation.unhide(post.id)
    }.also { result ->
        if (result is ApiResult.Success) mutableChanges.emit(PostChange.Visibility(post, hidden))
    }

    suspend fun publishPost(key: String, request: CreateSocialPostRequest) = safeApiCall {
        socialPublication.publish(key, request)
    }

    suspend fun withdrawPost(id: Long): ApiResult<PostChange.Withdrawn> {
        val deletion = safeApiCall { socialPublication.withdraw(id) }

        if (deletion is ApiResult.Error) return deletion

        val change = when (val read = socialPost(id, reveal = false)) {
            is ApiResult.Success -> PostChange.Withdrawn(id, read.data.takeIf { it.deleted && it.replyCount > 0 })
            is ApiResult.Error -> PostChange.Withdrawn(id,
                keepKnownReplies = read.code !in setOf(HTTP_FORBIDDEN, HTTP_NOT_FOUND, HTTP_GONE))
        }

        announce(change)

        return ApiResult.Success(change)
    }

    private companion object {
        const val CHANGES_BUFFER = 16
    }
}
