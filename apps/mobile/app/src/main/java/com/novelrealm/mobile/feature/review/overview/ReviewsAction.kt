package com.novelrealm.mobile.feature.review.overview

sealed interface ReviewsAction {
    data object Retry : ReviewsAction
    data object ReloadCurrent : ReviewsAction
    /** The member came back to the reviews, which read again the pages they show. */
    data object Returned : ReviewsAction
    data object LoadMore : ReviewsAction
    data object Arrived : ReviewsAction
    data class Rate(val rating: Int) : ReviewsAction
    data class ChangeBody(val body: String) : ReviewsAction
    data object ToggleSpoiler : ReviewsAction
    data object Save : ReviewsAction
    /** Sends again the publication that failed: the first goes through the composer. */
    data object RetryPublication : ReviewsAction
    data object Delete : ReviewsAction
    data class FinishDeletion(val noticeId: String, val undo: Boolean) : ReviewsAction
    data object AcknowledgeSave : ReviewsAction
}
