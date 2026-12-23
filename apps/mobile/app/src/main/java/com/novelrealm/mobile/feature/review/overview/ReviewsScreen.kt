package com.novelrealm.mobile.feature.review.overview

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.ScrollFloatingActionButton
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.ui.noticequeue.notices
import com.novelrealm.mobile.core.designsystem.connectivity.networkAvailable
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrMessageActionSpec
import com.novelrealm.mobile.core.designsystem.frame.NrPhase
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.client.model.ReviewResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.placeholder.LoadingScreen
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonPattern
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.ui.discussion.DiscussionError
import com.novelrealm.mobile.core.ui.lifecycle.ReloadEffect
import com.novelrealm.mobile.feature.review.list.ReviewList
import com.novelrealm.mobile.feature.review.list.ReviewReading

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewsScreen(navigation: ReviewsNavigation, modifier: Modifier = Modifier,
    viewModel: ReviewsViewModel = viewModel(factory = ReviewsViewModel.Factory)) {
    val page by viewModel.uiState.collectAsStateWithLifecycle()
    ReloadEffect { viewModel.onAction(ReviewsAction.Returned) }

    val deleting = page.deleting.isNotEmpty()
    val editorRoute = navigation.route?.edit ?: page.editorRoute
    var editing by rememberSaveable { mutableStateOf(editorRoute) }
    val close = {
        if (editing && !editorRoute) editing = false else navigation.onBack()
    }

    val back = reviewEditorBack(page, editing, close, viewModel::onAction)

    val list = rememberLazyListState()
    Column(modifier) {
        Scaffold(Modifier.weight(1f), bars = ScaffoldBars(topBar = { AppBar(page.title(editing && !deleting), options =
            AppBarOptions(navigateUp = back)) }, snackbarHost = {
            ReviewDeletionNotice(page, viewModel::onAction)
        }, floatingActionButton = {
            if (!editing && page.hasLoaded) {
                ScrollFloatingActionButton(stringResource(page.editButtonLabel), Icons.Outlined.RateReview,
                    { editing = true }, list)
            }
        })) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                page.ReviewBody(editing, navigation, list, viewModel::onAction)
            }
        }

        page.shareable?.takeUnless { editing && page.dirty }?.let { review ->
            ReviewPublication(review, page, navigation, viewModel::onAction)
        }
    }
}

@Composable
private fun ReviewDeletionNotice(page: ReviewsUiState, onAction: (ReviewsAction) -> Unit) {
    if (!page.isSaving) {
        NrSnackbarHost(NrNoticeQueue(page.deleting.notices()) { id, result ->
            onAction(ReviewsAction.FinishDeletion(id, result == NrNoticeResult.Performed))
        })
    }
}

@Composable
private fun ReviewsUiState.ReviewBody(editing: Boolean, navigation: ReviewsNavigation,
    list: LazyListState, onAction: (ReviewsAction) -> Unit) {
    val feedback = editorFeedback(this, onAction)

    when {
        isLoading -> LoadingScreen()
        !hasLoaded && error != null -> NrScreen(NrFrame.Detail(), feedback) {}
        deleting.isNotEmpty() -> {
            val visible = myReview?.let { withoutMyReview(it) } ?: this
            ReviewList(visible, list, navigation.reading(this), onAction)
        }
        editing -> MyReviewCard(this, onAction, Modifier.verticalScroll(rememberScrollState()))
        else -> ReviewList(this, list, navigation.reading(this), onAction)
    }
}

/** How the list shows each review: its text for a member who read that far, and its author's profile on a tap. */
private fun ReviewsNavigation.reading(page: ReviewsUiState) =
    ReviewReading(page.showReviewText || route?.caughtUp == true, openMember)

@Composable
@ReadOnlyComposable
private fun ReviewsUiState.title(editing: Boolean): String = when {
    !editing -> stringResource(R.string.review_overview_title)
    myReview == null -> stringResource(R.string.review_overview_write_label)
    else -> stringResource(R.string.review_overview_edit_label)
}

@Composable
private fun reviewEditorBack(page: ReviewsUiState, editing: Boolean, close: () -> Unit,
    onAction: (ReviewsAction) -> Unit): () -> Unit {
    val back = {
        val removal = page.deleting.firstOrNull()

        when {
            removal != null -> onAction(ReviewsAction.FinishDeletion(removal.notice.id, false))
            !page.isSaving -> {
                if (page.rejected) onAction(ReviewsAction.Returned)

                close()
            }
        }
    }

    BackHandler(enabled = editing, onBack = back)

    val finish by rememberUpdatedState {
        onAction(ReviewsAction.AcknowledgeSave)
        close()
    }

    SideEffect(page.saved) { if (page.saved) finish() }

    return back
}

@Composable
private fun editorFeedback(page: ReviewsUiState, onAction: (ReviewsAction) -> Unit): NrScreenFeedback {
    val retry = { onAction(ReviewsAction.Retry) }
    val message = NrMessage(stringResource(R.string.review_overview_unavailable_title), page.error?.resolve().orEmpty(),
        NrMessageActionSpec(stringResource(R.string.common_retry), retry))
    val offline = page.connectionFailed &&
        !networkAvailable()
    val phase = when {
        page.isLoading -> NrPhase.Loading(NrSkeletonPattern.Text)
        offline -> NrPhase.Offline(message.copy(title = stringResource(R.string.review_overview_offline_title)),
            hasContent = page.hasLoaded)
        page.error != null && !page.hasLoaded -> NrPhase.Error(message)
        else -> NrPhase.Content
    }

    return NrScreenFeedback(phase, banner = message.takeIf { page.hasLoaded && page.error != null && !offline })
}

@Composable
private fun ReviewPublication(review: ReviewResponse, page: ReviewsUiState, navigation: ReviewsNavigation,
    send: (ReviewsAction) -> Unit) {
    val postId = review.postId
    val failure = page.publicationError
    val label = when {
        postId != null -> R.string.feed_published_view_label
        failure != null -> R.string.feed_publish_retry_label
        else -> R.string.feed_publish_to_feed_label
    }

    val status = if (page.publishing) NrButtonStatus.Loading else NrButtonStatus.Ready

    Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
        if (postId == null && failure != null) DiscussionError(
            stringResource(R.string.ui_post_send_failure_message, failure.resolve()),
            Modifier.padding(horizontal = NrSpace.lg))

        NrButton(NrButtonSpec(stringResource(label), NrButtonKind.Text, status), {
            when {
                postId != null -> navigation.openPost(postId)
                failure != null -> send(ReviewsAction.RetryPublication)
                else -> navigation.share(review)
            }
        }, Modifier.fillMaxWidth())
    }
}
