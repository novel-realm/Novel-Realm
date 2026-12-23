package com.novelrealm.mobile.core.data.discussion

import com.novelrealm.client.api.ChapterCommentApi
import com.novelrealm.client.api.ChapterCommentFeedbackApi
import com.novelrealm.client.model.ChapterCommentResponse
import com.novelrealm.client.model.CommentReactionsResponse
import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.client.model.CreateChapterCommentRequest
import com.novelrealm.client.model.PageResponseChapterCommentResponse
import com.novelrealm.client.model.ReactToCommentRequest
import com.novelrealm.client.model.ReactorResponse
import com.novelrealm.client.model.UpdateChapterCommentRequest
import com.novelrealm.client.model.VoteOnCommentRequest
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.safeApiCall

private const val MOST_RECENT_FIRST = "recent"

class CommentRepository(
    private val commentApi: ChapterCommentApi,
    private val feedbackApi: ChapterCommentFeedbackApi,
) {

    suspend fun getComments(chapterId: Long, page: Int, size: Int): ApiResult<PageResponseChapterCommentResponse> =
        safeApiCall { commentApi.list(chapterId, sort = MOST_RECENT_FIRST, page = page, size = size) }

    suspend fun getCount(chapterId: Long): ApiResult<Long> = safeApiCall { commentApi.count(chapterId).count }

    /**
     * The number of comments of each chapter of a novel, in one call. The keys are chapter ids written as text, JSON
     * having no numeric keys, and a chapter without comments is absent.
     */
    suspend fun getCountsByNovel(novelId: Long): ApiResult<Map<Long, Long>> =
        safeApiCall { commentApi.countsByNovel(novelId).byChapterId() }

    suspend fun create(chapterId: Long, request: CreateChapterCommentRequest,
        key: String): ApiResult<ChapterCommentResponse> =
        safeApiCall { commentApi.create(chapterId, request, key) }

    suspend fun update(commentId: Long, body: String, mentionedUserIds: List<Long>): ApiResult<ChapterCommentResponse> =
        safeApiCall { commentApi.update(commentId, UpdateChapterCommentRequest(body, mentionedUserIds)) }

    /** Puts the emoji on the message, or takes it back when not [active]: sent twice, it counts once. */
    suspend fun react(commentId: Long, emoji: String, active: Boolean): ApiResult<CommentReactionsResponse> =
        safeApiCall { feedbackApi.react(commentId, ReactToCommentRequest(emoji, active)) }

    /** Who put which emoji on the message, newest first. */
    suspend fun reactors(commentId: Long): ApiResult<List<ReactorResponse>> =
        safeApiCall { feedbackApi.reactors(commentId) }

    /** Votes this way, or takes that vote back when not [active]: sent twice, it counts once. */
    suspend fun vote(commentId: Long, value: Int, active: Boolean): ApiResult<CommentVotesResponse> =
        safeApiCall { feedbackApi.vote(commentId, VoteOnCommentRequest(value, active)) }

    suspend fun delete(commentId: Long): ApiResult<Unit> = safeApiCall { commentApi.delete(commentId) }

    private fun Map<String, Long>.byChapterId(): Map<Long, Long> =
        mapNotNull { (chapterId, count) -> chapterId.toLongOrNull()?.let { it to count } }.toMap()
}
