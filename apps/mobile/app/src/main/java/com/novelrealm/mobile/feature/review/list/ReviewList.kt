package com.novelrealm.mobile.feature.review.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.client.model.ReviewResponse
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.connectivity.networkAvailable
import com.novelrealm.mobile.core.designsystem.paging.NrLoadingFooter
import com.novelrealm.mobile.core.designsystem.paging.NrPageError
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreen
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect
import com.novelrealm.mobile.feature.review.overview.ReviewsAction
import com.novelrealm.mobile.feature.review.overview.ReviewsUiState
import com.novelrealm.mobile.feature.review.rating.ReviewRow
import com.novelrealm.mobile.feature.review.rating.ReviewSummarySection

@Composable
internal fun ReviewList(page: ReviewsUiState, list: LazyListState, reading: ReviewReading,
    onAction: (ReviewsAction) -> Unit) {
    if (page.canLoadMore && page.pageError == null) {
        LoadMoreEffect(list) { onAction(ReviewsAction.LoadMore) }
    }

    val offline = page.connectionFailed &&
        !networkAvailable()

    // The app's strip tells the device is offline: the list says it only when it has no review to show instead.
    val error = if (offline) stringResource(R.string.review_overview_offline_title)
        .takeIf { page.reviews.isEmpty() } else page.error?.resolve()

    val empty = page.hasLoaded && page.reviews.isEmpty() && error == null
    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            error?.let { message -> item("reviews-error") {
                RetryMessage(message) { onAction(ReviewsAction.Retry) }
            } }

            if (page.reviews.isNotEmpty()) reviewContent(page, reading)

            reviewPagination(page, onAction)
        }

        if (empty) EmptyScreen(stringResource(R.string.review_list_empty))
    }
}

private fun LazyListScope.reviewPagination(page: ReviewsUiState, onAction: (ReviewsAction) -> Unit) {
    if (page.isLoadingMore) item("reviews-more") { NrLoadingFooter() }
    page.pageError?.let { message -> item("reviews-retry") {
        NrPageError(message.resolve(), { onAction(ReviewsAction.LoadMore) })
    } }
}

private fun LazyListScope.reviewContent(page: ReviewsUiState, reading: ReviewReading) {
    val showBody = { review: ReviewResponse -> reading.caughtUp || review.id == page.myReview?.id }
    val average = page.summary?.average ?: page.reviews.takeIf { it.size.toLong() == page.totalReviews }
        ?.map { it.rating }?.average()
    val count = page.summary?.count ?: page.totalReviews

    item("reviews-summary") { ReviewSummarySection(average, count) }
    items(page.reviews, key = { "review-${it.id}" }) { review ->
        ReviewRow(review, showBody(review), reading.openMember)
    }
}

@Composable
private fun RetryMessage(message: String, onRetry: () -> Unit) {
    Column(Modifier.padding(NrSpace.lg)) {
        NrText(NrTextRole.Secondary, message)
        NrButton(NrButtonSpec(stringResource(R.string.common_retry), NrButtonKind.Text), onRetry)
    }
}
