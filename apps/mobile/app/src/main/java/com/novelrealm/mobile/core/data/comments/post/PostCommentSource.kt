package com.novelrealm.mobile.core.data.comments.post

import com.novelrealm.client.api.PostCommentApi
import com.novelrealm.client.model.CreateChapterCommentRequest
import com.novelrealm.client.model.ReactToCommentRequest
import com.novelrealm.client.model.Target
import com.novelrealm.client.model.VoteOnCommentRequest
import com.novelrealm.mobile.core.data.comments.discussion.ANY_BLOCK
import com.novelrealm.mobile.core.data.comments.discussion.CommentMessage
import com.novelrealm.mobile.core.data.comments.discussion.DiscussionOrigin
import com.novelrealm.mobile.core.data.comments.discussion.EditComment
import com.novelrealm.mobile.core.data.comments.discussion.LocatedPage
import com.novelrealm.mobile.core.data.comments.discussion.PagedCommentSource
import com.novelrealm.mobile.core.data.comments.discussion.sort
import com.novelrealm.mobile.core.data.comments.discussion.toDiscussionPage
import com.novelrealm.mobile.core.data.comments.discussion.updateRequest
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.notification.NotificationRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.safeApiCall
import com.novelrealm.mobile.core.ui.comment.discussion.CommentOrder
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

internal class PostDiscussionStore(
    private val api: PostCommentApi,
    val composer: DiscussionComposerStore,
    val drafts: DraftFolder?,
    private val notifications: NotificationRepository,
) {
    fun source(postId: Long, revealed: () -> Boolean) = PostCommentSource(api, postId, notifications, revealed)
}

internal class PostCommentSource(
    private val api: PostCommentApi,
    private val postId: Long,
    private val notifications: NotificationRepository,
    private val revealed: () -> Boolean,
) : PagedCommentSource {
    private val unread = mutableSetOf<Long>()
    override val changes: Flow<Int?> = notifications.postReplies.filter { it.postId == postId }.map {
        unread += it.replyId
        ANY_BLOCK
    }

    override suspend fun markSeen(id: Long) {
        if (!unread.remove(id)) return

        if (notifications.readTarget("POST_COMMENT", id) is ApiResult.Error) unread += id
    }

    override val origin = DiscussionOrigin(Target.REPLY, "post")
    override val edit: EditComment = { id, message ->
        safeApiCall { api.update(id, message.updateRequest(), revealed()).toThreadComment() }
    }

    override val locate: suspend (Long, CommentOrder, Int) -> ApiResult<LocatedPage?> = { id, order, size ->
        safeApiCall {
            val location = api.locate(id, order.sort, size, revealed())

            if (location.postId != postId) null else LocatedPage(location.page,
                api.list(postId, order.sort, location.page, size, revealed()).toDiscussionPage())
        }
    }

    override suspend fun page(order: CommentOrder, page: Int, size: Int) = safeApiCall {
        api.list(postId, order.sort, page, size, revealed()).toDiscussionPage()
    }

    override fun request(message: CommentMessage, parentId: Long?): CreateChapterCommentRequest {
        // A pending 1.13 reply has only a body. An empty list would make the outbox issue a different key.
        val request = super.request(message, parentId)

        return request.copy(mentionedUserIds = message.mentionedUserIds.ifEmpty { null })
    }

    override suspend fun send(request: CreateChapterCommentRequest, key: String) = safeApiCall {
        api.create(postId, request, key, revealed()).toThreadComment()
    }

    override suspend fun delete(id: Long) = safeApiCall { api.delete(id) }

    override suspend fun vote(id: Long, value: Int, active: Boolean) = safeApiCall {
        api.vote(id, VoteOnCommentRequest(value, active), revealed())
    }

    override suspend fun react(id: Long, emoji: String, active: Boolean) = safeApiCall {
        api.react(id, ReactToCommentRequest(emoji, active), revealed())
    }

    override suspend fun reactors(id: Long) = safeApiCall { api.reactors(id, revealed()) }

    override suspend fun suggest(replyTo: Long?, query: String) = safeApiCall {
        api.suggest(postId, query, replyTo, revealed())
    }
}
