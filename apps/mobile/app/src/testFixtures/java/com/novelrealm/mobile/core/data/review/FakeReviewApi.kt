package com.novelrealm.mobile.core.data.review

import com.novelrealm.client.api.ReviewApi
import com.novelrealm.client.model.PageResponseReviewResponse
import com.novelrealm.client.model.ReviewResponse
import com.novelrealm.client.model.ReviewSummaryResponse
import com.novelrealm.client.model.UpsertReviewRequest

/**
 * A [ReviewApi] that answers each call through its `on...` handler, which a test replaces to answer, record, fail or
 * wait. A call no test set up answers empty, or fails when it has no empty answer.
 */
class FakeReviewApi : ReviewApi {

    var onList: suspend (page: Int) -> PageResponseReviewResponse = { reviewPage() }
    var onSummary: suspend (Long) -> ReviewSummaryResponse = { throw UnsupportedOperationException() }
    var onMyReview: suspend (Long) -> ReviewResponse = { throw UnsupportedOperationException() }
    var onUpsert: suspend (UpsertReviewRequest) -> ReviewResponse = { throw UnsupportedOperationException() }
    var onDeleteMine: suspend (Long) -> Unit = {}

    override suspend fun list(novelId: Long, page: Int?, size: Int?): PageResponseReviewResponse = onList(page ?: 0)

    override suspend fun summary(novelId: Long): ReviewSummaryResponse = onSummary(novelId)

    override suspend fun myReview(novelId: Long): ReviewResponse = onMyReview(novelId)

    override suspend fun upsert(novelId: Long, upsertReviewRequest: UpsertReviewRequest): ReviewResponse =
        onUpsert(upsertReviewRequest)

    override suspend fun deleteMine(novelId: Long, reviewId: Long?) = onDeleteMine(novelId)
}
