package com.novelrealm.mobile.feature.review.overview

sealed interface ReviewsAction {
    data object Retry : ReviewsAction
    data object ReloadCurrent : ReviewsAction
    /** The member came back to the reviews, which read again the pages they show. */
    data object Returned : ReviewsAction
    data object LoadMore : ReviewsAction
    data class Rate(val rating: Int) : ReviewsAction
    data class ChangeBody(val body: String) : ReviewsAction
    data object Save : ReviewsAction
    data object Publish : ReviewsAction
    data object Delete : ReviewsAction
    data class FinishDeletion(val noticeId: String, val undo: Boolean) : ReviewsAction
    /** The member left the editor without saving: the form goes back to the published review. */
    data object DiscardDraft : ReviewsAction
    data object AcknowledgeSave : ReviewsAction
}
