package com.novelrealm.mobile.core.data.review

import com.novelrealm.client.api.ReviewApi
import com.novelrealm.client.model.PageResponseReviewResponse
import com.novelrealm.mobile.core.data.account.RestrictionChange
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

/** The reviews of a page: the list of the server is numbered, page after page. */
internal const val REVIEWS_PER_PAGE = 10

/**
 * The reviews of a novel. [restrictions] changes whose reviews the server lists, so that an open list follows it.
 * [rated] takes each average the server gives with its count, which the page of the novel shows too.
 */
class ReviewRepository(
    private val reviewApi: ReviewApi,
    val changes: Flow<PostChange> = emptyFlow(),
    val restrictions: Flow<RestrictionChange> = emptyFlow(),
    private val rated: suspend (Long, ReviewSummaryResponse) -> Unit = { _, _ -> },
    private val announce: (PostChange) -> Unit = {},
) {

    suspend fun getReviews(novelId: Long, page: Int): ApiResult<PageResponseReviewResponse> =
        safeApiCall { reviewApi.list(novelId, page = page, size = REVIEWS_PER_PAGE) }

    suspend fun getSummary(novelId: Long): ApiResult<ReviewSummaryResponse> =
        safeApiCall { reviewApi.summary(novelId) }.also { result -> result.dataOrNull()?.let { rated(novelId, it) } }

    /** An error with code 404 means the user has not reviewed the novel yet. */
    suspend fun getMyReview(novelId: Long): ApiResult<ReviewResponse> = safeApiCall { reviewApi.myReview(novelId) }

    /** Zero requests creation only. Omitting the id would let an old screen overwrite a replacement. */
    suspend fun upsertMyReview(novelId: Long, draft: ReviewDraft) = safeApiCall {
        val request = UpsertReviewRequest(rating = draft.rating, body = draft.body.trim().ifBlank { null },
            expectedReviewId = draft.reviewId ?: 0L, spoiler = draft.spoiler)

        reviewApi.upsert(novelId, request)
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
