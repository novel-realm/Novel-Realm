package com.novelrealm.mobile.core.data.review

import com.novelrealm.client.api.ReviewApi
import com.novelrealm.client.model.CreateSocialPostRequest
import com.novelrealm.client.model.PageResponseReviewResponse
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.client.model.ReviewResponse
import com.novelrealm.client.model.ReviewSummaryResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.UpsertReviewRequest
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.safeApiCall
import com.novelrealm.mobile.core.network.hasReason
import com.novelrealm.mobile.core.network.isTransient
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

private const val PAGE_SIZE = 10

class ReviewRepository(
    private val reviewApi: ReviewApi,
    private val publish: suspend (String, Long) -> ApiResult<Long>,
    val changes: Flow<PostChange> = emptyFlow(),
    private val announce: (PostChange) -> Unit = {},
) {

    suspend fun getReviews(novelId: Long, page: Int): ApiResult<PageResponseReviewResponse> =
        safeApiCall { reviewApi.list(novelId, page = page, size = PAGE_SIZE) }

    suspend fun getSummary(novelId: Long): ApiResult<ReviewSummaryResponse> = safeApiCall { reviewApi.summary(novelId) }

    /** An error with code 404 means the user has not reviewed the novel yet. */
    suspend fun getMyReview(novelId: Long): ApiResult<ReviewResponse> = safeApiCall { reviewApi.myReview(novelId) }

    /** Zero requests creation only. Omitting the id would let an old screen overwrite a replacement. */
    suspend fun upsertMyReview(novelId: Long, reviewId: Long?, rating: Int, body: String?) = safeApiCall {
        reviewApi.upsert(novelId, UpsertReviewRequest(rating = rating, body = body, expectedReviewId = reviewId ?: 0L))
    }

    /** Another device may already have published this review since the screen opened. */
    suspend fun share(novelId: Long, review: ReviewResponse, key: String): ApiResult<ReviewResponse> {
        val result = publish(key, review.id)

        return when (result) {
            is ApiResult.Success -> ApiResult.Success(review.copy(postId = result.data))
            is ApiResult.Error -> {
                // A share on another device can consume the last slot before the API checks for a duplicate.
                if (result.reason != "REVIEW_ALREADY_POSTED" && result.reason != "POST_DAILY_LIMIT") return result

                val existing = getMyReview(novelId).dataOrNull()?.takeIf { it.id == review.id && it.postId != null }

                existing?.let { ApiResult.Success(it) } ?: result
            }
        }
    }

    /** Reconcile a lost acknowledgement with the current review, which may already be a replacement. */
    suspend fun deleteMyReview(novelId: Long, reviewId: Long): ApiResult<ReviewResponse?> {
        val removal = safeApiCall { reviewApi.deleteMine(novelId, reviewId) }
        val result = when (removal) {
            is ApiResult.Success -> ApiResult.Success(null)
            is ApiResult.Error -> reconcileRemoval(novelId, reviewId, removal)
        }

        if (result is ApiResult.Success) announce(PostChange.Detached(SocialPostKind.REVIEW, reviewId))

        return result
    }

    private suspend fun reconcileRemoval(novelId: Long, reviewId: Long,
        failure: ApiResult.Error): ApiResult<ReviewResponse?> {
        if (!failure.isTransient && !failure.isMissingReview) return failure

        return when (val current = getMyReview(novelId)) {
            is ApiResult.Success -> if (current.data.id != reviewId) current else failure
            is ApiResult.Error -> if (current.isMissingReview) ApiResult.Success(null) else failure
        }
    }
}

internal val ApiResult.Error.isMissingReview get() = hasReason("REVIEW_NOT_FOUND", HTTP_NOT_FOUND)

internal suspend fun SocialPublicationRepository.publishReview(key: String, id: Long): ApiResult<Long> =
    when (val result = publishPost(key, CreateSocialPostRequest(reviewId = id))) {
        is ApiResult.Error -> result
        is ApiResult.Success -> ApiResult.Success(result.data.id)
    }
