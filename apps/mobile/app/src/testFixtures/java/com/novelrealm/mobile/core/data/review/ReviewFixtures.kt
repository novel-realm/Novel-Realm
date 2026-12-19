package com.novelrealm.mobile.core.data.review

import com.novelrealm.client.model.PageResponseReviewResponse
import com.novelrealm.client.model.ReviewResponse
import com.novelrealm.client.model.ReviewSummaryResponse

// The generated models have no default values: these fill what a test does not look at.

fun reviewResponse(id: Long, userId: Long, rating: Int = 0, body: String? = null) = ReviewResponse(
    avatarUrl = null,
    body = body,
    createdAt = "",
    id = id,
    pseudo = "",
    postId = null,
    rating = rating,
    updatedAt = "",
    userId = userId,
)

fun reviewSummaryResponse(count: Long = 0) =
    ReviewSummaryResponse(average = 0.0, count = count, distribution = emptyMap())

fun reviewPage(reviews: List<ReviewResponse> = emptyList(), number: Int = 0, pages: Int = 1) =
    PageResponseReviewResponse(
        content = reviews,
        page = number,
        propertySize = reviews.size,
        totalElements = reviews.size.toLong(),
        totalPages = pages,
    )
