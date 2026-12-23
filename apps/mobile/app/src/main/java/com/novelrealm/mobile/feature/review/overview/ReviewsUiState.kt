package com.novelrealm.mobile.feature.review.overview

import com.novelrealm.client.model.PageResponseReviewResponse
import com.novelrealm.client.model.ReviewResponse
import com.novelrealm.client.model.ReviewSummaryResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.outbox.OutboxPhase
import com.novelrealm.mobile.core.data.outbox.PostFailure
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.review.ReviewRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import com.novelrealm.mobile.feature.review.rating.RatingRange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.serialization.Serializable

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
    val publication: OutboxPhase? = null,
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
    val busy get() = isSaving || deleting.isNotEmpty()
    val writable get() = hasLoaded && !isLoading && !busy && !draftConflict
    val canSave get() = myRating in RatingRange && myBody.trim().length <= REVIEW_LENGTH && writable
    val canLoadMore get() = hasLoaded && !isLoading && !isLoadingMore && !busy && !endReached && error == null

    /** A review on its way to the feed stays until it is there: deleting it now could cross its publication. */
    val canDelete get() = writable && !publishing

    val shareable get() = myReview?.takeUnless { rejected || isSaving || deleting.isNotEmpty() }
    val publishing get() = publication != null && publication !is OutboxPhase.Failed

    /** Why the review did not reach the feed. It names no book, so that nothing else than its request can fail. */
    val publicationError get() = (publication as? OutboxPhase.Failed)?.let { failed ->
        (failed.reason as? PostFailure.Request)?.error?.toUiText()
            ?: UiText.Resource(R.string.ui_post_interrupted_message)
    }

    val myReviewForm get() = MyReviewForm(myRating, myBody, myReview != null, canSave)
}

internal fun ReviewsUiState.reloading(replaceDraft: Boolean) = copy(
    isLoading = !hasLoaded || replaceDraft, isLoadingMore = false, error = null, pageError = null,
)

internal fun ReviewsUiState.loaded(firstPage: PageResponseReviewResponse, summary: ReviewSummaryResponse?,
    mine: ReviewResponse?, replaceDraft: Boolean) = copy(
    isLoading = false, hasLoaded = true, summary = summary, myReview = mine, connectionFailed = false,
    rejected = false, draft = draft?.takeUnless { replaceDraft || it.isPublished(mine) },
    formError = formError.takeUnless { replaceDraft },
    reviews = firstPage.content, totalReviews = firstPage.totalElements, endReached = firstPage.isLastPage,
)

internal fun ReviewsUiState.nextPageLoaded(page: PageResponseReviewResponse) =
    copy(isLoadingMore = false, totalReviews = page.totalElements,
        reviews = (reviews + page.content).distinctBy { it.id },
        endReached = page.isLastPage)

internal fun ReviewsUiState.firstPageReloaded(page: PageResponseReviewResponse) =
    copy(reviews = page.content, totalReviews = page.totalElements, endReached = page.isLastPage, pageError = null)

/**
 * Each time the server changes which reviews it lists to the member, the state without those it takes away: the reviews
 * read again leave those far down as they were.
 */
internal fun ReviewRepository.visibility(): Flow<(ReviewsUiState) -> ReviewsUiState> = merge(
    restrictions.map { change -> { state -> state.without { change.active && it.userId == change.memberId } } },
    changes.filterIsInstance<PostChange.ReviewReported>().map { change -> { state ->
        state.without { it.id == change.id }
    } },
)

private fun ReviewsUiState.without(hidden: (ReviewResponse) -> Boolean) = copy(reviews = reviews.filterNot(hidden))

internal fun ReviewResponse.withoutPost(withdrawn: Long?) =
    if (postId != null && postId == withdrawn) copy(postId = null) else this

/** [fresh] takes the place of the review [shown] when it was asked for; an edit saved since only gets its post. */
internal fun ReviewsUiState.republished(shown: ReviewResponse?, fresh: ReviewResponse) = when {
    myReview == shown -> copy(myReview = fresh)
    myReview?.id == fresh.id -> copy(myReview = myReview.copy(postId = fresh.postId))
    else -> this
}

internal fun ReviewsUiState.withoutMyReview(review: ReviewResponse, replacement: ReviewResponse? = null) = copy(
    myReview = replacement,
    draft = if (replacement == null) ReviewDraft(null, review.rating, review.body.orEmpty()) else null,
    reviews = reviews.filterNot { it.id == review.id }, totalReviews = (totalReviews - 1).coerceAtLeast(0),
    summary = null,
)

internal val PageResponseReviewResponse.isLastPage get() = page >= totalPages - 1

internal fun ReviewsUiState.refused(error: ApiResult.Error): ReviewsUiState {
    val conflict = error.reason == "REQUEST_CONFLICT"

    return copy(isSaving = false, rejected = conflict,
        formError = if (conflict) null else error.toUiText())
}

data class MyReviewForm(val rating: Int, val body: String, val published: Boolean, val canSave: Boolean)

/** A merge can replace the original review. A new draft has no review to overwrite. */
@Serializable
data class ReviewDraft(val reviewId: Long?, val rating: Int, val body: String) {
    /** True while the draft changes nothing of the [published] review, or holds nothing when there is none. */
    internal fun repeats(published: ReviewResponse?): Boolean =
        rating == (published?.rating ?: 0) && body == published?.body.orEmpty()

    /** True when the server already has this draft, as after a save whose answer was lost. */
    internal fun isPublished(published: ReviewResponse?): Boolean = copy(body = body.trim()).repeats(published)
}
