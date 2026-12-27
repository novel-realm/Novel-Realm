package com.novelrealm.mobile.feature.review.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.connectivity.networkAvailable
import com.novelrealm.mobile.core.designsystem.highlight.rememberArrivalFlash
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Opacity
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
internal fun ReviewList(page: ReviewsUiState, list: LazyListState, openMember: (Long) -> Unit,
    onAction: (ReviewsAction) -> Unit) {
    if (page.arrival == null && page.canLoadMore && page.pageError == null) {
        LoadMoreEffect(list) { onAction(ReviewsAction.LoadMore) }
    }

    // The highlight must finish even when scrolling disposes the row, so paging can resume.
    val highlight = Modifier.reviewArrival(page, list, onAction)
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

            if (page.reviews.isNotEmpty()) reviewContent(page, openMember, highlight)

            reviewPagination(page, onAction)
        }

        if (empty) EmptyScreen(stringResource(R.string.review_list_empty))
    }
}

@Composable
private fun Modifier.reviewArrival(page: ReviewsUiState, list: LazyListState,
    onAction: (ReviewsAction) -> Unit): Modifier {
    val target = page.arrival ?: return this
    val index = page.reviews.indexOfFirst { it.id == target }

    return if (index < 0) {
        SideEffect(target, page.reviews, page.canLoadMore, page.pageError, page.endReached) {
            when {
                page.endReached -> onAction(ReviewsAction.Arrived)
                page.canLoadMore && page.pageError == null -> onAction(ReviewsAction.LoadMore)
            }
        }

        this
    } else {
        LaunchedEffect(list, target, index) { list.scrollToItem(index + 1) }

        val flash = rememberArrivalFlash { onAction(ReviewsAction.Arrived) }
        val accent = MaterialTheme.colorScheme.primary

        then(flash.modifier).drawBehind { drawRect(accent.copy(alpha = Opacity.pressed * flash.level)) }
    }
}

private fun LazyListScope.reviewPagination(page: ReviewsUiState, onAction: (ReviewsAction) -> Unit) {
    if (page.isLoadingMore) item("reviews-more") { NrLoadingFooter() }
    page.pageError?.let { message -> item("reviews-retry") {
        NrPageError(message.resolve(), { onAction(ReviewsAction.LoadMore) })
    } }
}

private fun LazyListScope.reviewContent(page: ReviewsUiState, openMember: (Long) -> Unit, highlight: Modifier) {
    val average = page.summary?.average ?: page.reviews.takeIf { it.size.toLong() == page.totalReviews }
        ?.map { it.rating }?.average()
    val count = page.summary?.count ?: page.totalReviews

    item("reviews-summary") { ReviewSummarySection(average, count) }
    items(page.reviews, key = { "review-${it.id}" }) { review ->
        val modifier = if (review.id == page.arrival) highlight else Modifier

        ReviewRow(review, review.id == page.myReview?.id, openMember, modifier)
    }
}

@Composable
private fun RetryMessage(message: String, onRetry: () -> Unit) {
    Column(Modifier.padding(NrSpace.lg)) {
        NrText(NrTextRole.Secondary, message)
        NrButton(NrButtonSpec(stringResource(R.string.common_retry), NrButtonKind.Text), onRetry)
    }
}
