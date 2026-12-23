package com.novelrealm.mobile.core.data.publication

import com.novelrealm.mobile.core.data.session.SessionScoped
import com.novelrealm.mobile.core.data.session.AccountKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.novelrealm.client.model.Target as ReportKind
import com.novelrealm.client.model.SocialReplyResponse
import com.novelrealm.client.api.MemberSafetyApi
import com.novelrealm.client.api.PostConversationApi
import com.novelrealm.client.api.PostModerationApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.api.SocialPublicationApi
import com.novelrealm.client.model.CreateSocialPostRequest
import com.novelrealm.client.model.SocialActorResponse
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

internal data class ReportReceipt(val kind: ReportKind, val id: Long, val author: SocialActorResponse)

/** Confirm one target at a time, even across rotation. Ignore responses from a previous session. */
internal class ReportReceipts : SessionScoped {
    private val pending = MutableStateFlow<List<ReportReceipt>>(emptyList())
    val entries = pending.asStateFlow()

    @Volatile var session = Any()
        private set

    @Synchronized
    fun offer(owner: Any, receipt: ReportReceipt) {
        if (owner === session) pending.value += receipt
    }

    @Synchronized
    fun take(receipt: ReportReceipt): Boolean {
        if (pending.value.firstOrNull() !== receipt) return false

        pending.value = pending.value.drop(1)

        return true
    }

    override fun onSessionStarted(account: AccountKey) = onSessionEnded()

    @Synchronized
    override fun onSessionEnded() {
        session = Any()
        pending.value = emptyList()
    }
}

class SocialPublicationRepository(
    private val socialFeed: SocialFeedApi,
    private val postConversation: PostConversationApi,
    private val socialPublication: SocialPublicationApi,
    private val memberSafety: MemberSafetyApi,
    private val moderation: PostModerationApi,
) {
    private val mutableChanges = MutableSharedFlow<PostChange>(extraBufferCapacity = CHANGES_BUFFER)

    internal val reportReceipts = ReportReceipts()
    internal val hiddenFromPage = HiddenPosts()

    /** Post changes across all tabs and the detail page, as the server confirmed them. */
    val changes: SharedFlow<PostChange> = mutableChanges.asSharedFlow()

    fun announce(change: PostChange) {
        mutableChanges.tryEmit(change)
    }

    /** Reads a post; the lists that show it learn how many replies it has now. */
    suspend fun socialPost(id: Long, reveal: Boolean) = safeApiCall {
        if (reveal) socialFeed.reveal(id) else socialFeed.post(id)
    }.also { result ->
        if (result is ApiResult.Success) announce(PostChange.Replied(id, result.data.replyCount))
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

    suspend fun reportPost(post: SocialPostResponse, reason: ReportReason): ApiResult<Unit> {
        val session = reportReceipts.session
        val result = safeApiCall { memberSafety.reportPost(post.id, SocialReportRequest(reasonCode = reason)) }

        if (result is ApiResult.Success && session === reportReceipts.session) {
            mutableChanges.emit(PostChange.Visibility(post, true))
            reportReceipts.offer(session, ReportReceipt(ReportKind.POST, post.id, post.author))
        }

        return result
    }

    suspend fun reportReply(id: Long, reason: ReportReason, reply: SocialReplyResponse): ApiResult<Unit> {
        val session = reportReceipts.session
        val result = safeApiCall { memberSafety.reportReply(id, reply.id, SocialReportRequest(reasonCode = reason)) }

        if (result is ApiResult.Success) {
            reportReceipts.offer(session, ReportReceipt(ReportKind.REPLY, reply.id, reply.author))
        }

        return result
    }

    suspend fun removeReply(id: Long, replyId: Long) = safeApiCall { postConversation.removeReply(id, replyId) }

    /** « Masquer »: the post leaves the member's Fil, or comes back when [hidden] is false. */
    suspend fun hidePost(post: SocialPostResponse, hidden: Boolean) = safeApiCall {
        if (hidden) moderation.hide(post.id) else moderation.unhide(post.id)
    }.also { result ->
        if (result is ApiResult.Success) mutableChanges.emit(PostChange.Visibility(post, hidden))
    }

    /** Whatever publishes a post, the open lists learn of it here; not those of an account signed in since. */
    suspend fun publishPost(key: String, request: CreateSocialPostRequest): ApiResult<SocialPostResponse> {
        val session = reportReceipts.session
        val result = safeApiCall { socialPublication.publish(key, request) }

        if (result is ApiResult.Success && session === reportReceipts.session) {
            announce(PostChange.Published(result.data))
        }

        return result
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
