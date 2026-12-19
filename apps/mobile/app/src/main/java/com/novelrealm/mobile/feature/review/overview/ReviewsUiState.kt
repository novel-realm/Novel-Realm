package com.novelrealm.mobile.feature.review.overview

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.model.PageResponseReviewResponse
import com.novelrealm.client.model.ReviewResponse
import com.novelrealm.client.model.ReviewSummaryResponse
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import com.novelrealm.mobile.feature.review.rating.RatingRange

data class ReviewsUiState(
    val isLoading: Boolean = true,
    val error: UiText? = null,
    val summary: ReviewSummaryResponse? = null,
    val reviews: List<ReviewResponse> = emptyList(),
    val isLoadingMore: Boolean = false,
    val endReached: Boolean = false,
    val myReview: ReviewResponse? = null,
    val draft: ReviewDraft? = null,
    val rejected: Boolean = false,
    val isSaving: Boolean = false,
    val deleting: List<PendingCommit<Long>> = emptyList(),
    val publishing: Boolean = false,
    val publishFailed: Boolean = false,
    val formError: UiText? = null,
    val pageError: UiText? = null,
    val hasLoaded: Boolean = false,
    val saved: Boolean = false,
    val connectionFailed: Boolean = false,
    val editorRoute: Boolean = false,
    val totalReviews: Long = 0,
    val finishedLocally: Boolean = false,
) {
    val showReviewText get() = finishedLocally || summary?.reviewTextVisible == true
    val dirty get() = draft != null
    val myRating get() = draft?.rating ?: myReview?.rating ?: 0
    val myBody get() = draft?.body ?: myReview?.body.orEmpty()
    val draftConflict get() = rejected || (draft != null && hasLoaded && draft.reviewId != myReview?.id)
    val busy get() = isSaving || publishing || deleting.isNotEmpty()
    val writable get() = hasLoaded && !isLoading && !busy && !draftConflict
    val canSave get() = myRating in RatingRange && myBody.trim().length <= REVIEW_LENGTH && writable
    val canLoadMore get() = hasLoaded && !isLoading && !isLoadingMore && !busy && !endReached && error == null

    val shareable get() = myReview?.takeUnless { dirty || rejected || isSaving || deleting.isNotEmpty() }

    val myReviewForm get() = MyReviewForm(myRating, myBody, myReview != null, canSave)
}

internal fun ReviewsUiState.reloading(replaceDraft: Boolean) = copy(
    isLoading = !hasLoaded || replaceDraft, isLoadingMore = false, error = null, pageError = null,
)

internal fun ReviewsUiState.loaded(firstPage: PageResponseReviewResponse, summary: ReviewSummaryResponse?,
    mine: ReviewResponse?, replaceDraft: Boolean) = copy(
    isLoading = false, hasLoaded = true, summary = summary, myReview = mine, connectionFailed = false,
    publishFailed = publishFailed && mine?.id == myReview?.id && mine?.postId == null,
    rejected = false, draft = draft.takeUnless { replaceDraft }, formError = formError.takeUnless { replaceDraft },
    reviews = firstPage.content, totalReviews = firstPage.totalElements, endReached = firstPage.isLastPage,
)

internal fun ReviewsUiState.nextPageLoaded(page: PageResponseReviewResponse) =
    copy(isLoadingMore = false, totalReviews = page.totalElements,
        reviews = (reviews + page.content).distinctBy { it.id },
        endReached = page.isLastPage)

internal fun ReviewsUiState.firstPageReloaded(page: PageResponseReviewResponse) =
    copy(reviews = page.content, totalReviews = page.totalElements, endReached = page.isLastPage, pageError = null)

internal fun ReviewResponse.withoutPost(withdrawn: Long?) =
    if (postId != null && postId == withdrawn) copy(postId = null) else this

internal fun ReviewsUiState.withoutMyReview(review: ReviewResponse, replacement: ReviewResponse? = null) = copy(
    myReview = replacement, publishFailed = false,
    draft = if (replacement == null) ReviewDraft(null, review.rating, review.body.orEmpty()) else null,
    reviews = reviews.filterNot { it.id == review.id }, totalReviews = (totalReviews - 1).coerceAtLeast(0),
    summary = null,
)

internal val PageResponseReviewResponse.isLastPage get() = page >= totalPages - 1

data class MyReviewForm(val rating: Int, val body: String, val published: Boolean, val canSave: Boolean)

private const val DRAFT_RATING = "draft-rating"
private const val DRAFT_BODY = "draft-body"
private const val DRAFT_REVIEW = "draft-review-id"

/** A merge can replace the original review. A new draft has no review to overwrite. */
data class ReviewDraft(val reviewId: Long?, val rating: Int, val body: String)

internal var SavedStateHandle.reviewDraft: ReviewDraft?
    get() = get<String>(DRAFT_BODY)?.let { ReviewDraft(get(DRAFT_REVIEW), get<Int>(DRAFT_RATING) ?: 0, it) }
    set(value) {
        if (value == null) {
            remove<Long>(DRAFT_REVIEW)
            remove<Int>(DRAFT_RATING)
            remove<String>(DRAFT_BODY)
        } else {
            this[DRAFT_REVIEW] = value.reviewId
            this[DRAFT_RATING] = value.rating
            this[DRAFT_BODY] = value.body
        }
    }
