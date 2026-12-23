package com.novelrealm.mobile.feature.review.overview

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.PageResponseReviewResponse
import com.novelrealm.client.model.ReviewResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.noticequeue.DeferredCommits
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.data.outbox.OutboxPhase
import com.novelrealm.mobile.core.data.paging.ListSlice
import com.novelrealm.mobile.core.data.paging.READ_AGAIN_ROWS
import com.novelrealm.mobile.core.data.paging.over
import com.novelrealm.mobile.core.data.paging.readAgain
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.review.REVIEWS_PER_PAGE
import com.novelrealm.mobile.core.data.review.isMissingReview
import com.novelrealm.mobile.core.data.review.ReviewRepository
import com.novelrealm.mobile.core.data.review.ReviewSharing
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isConnectionFailure
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.map
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val FIRST_PAGE = 0
private const val EDITOR_ROUTE = "review-editor-route"

/**
 * The reviews of a novel and the member's own. What they write stays on the phone until it is saved, whatever closes
 * the editor, and the published review stays shareable meanwhile. Its publication in the feed leaves through the
 * outbox of posts, whose phase shows here.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReviewsViewModel(
    private val novelId: Long,
    private val reviewRepository: ReviewRepository,
    private val sharing: ReviewSharing,
    private val drafts: DraftFolder?,
    chapterRepository: ChapterRepository,
    savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(ReviewsUiState(editorRoute = savedState[EDITOR_ROUTE] ?: false))
    val uiState: StateFlow<ReviewsUiState> = mutableUiState.asStateFlow()
    private val deletions = DeferredCommits<Long>(viewModelScope) { pending ->
        mutableUiState.update { it.copy(deleting = pending) }
    }

    private var nextPage = FIRST_PAGE
    private var request: Job? = null

    private var withdrawn: Long? = null

    private val draftName = "review-$novelId"
    private val opening = viewModelScope.launch {
        val kept = drafts?.load(draftName, ReviewDraft.serializer())

        mutableUiState.update { it.copy(draft = kept) }
    }

    init {
        viewModelScope.launch {
            uiState.map { it.myReview?.id }.distinctUntilChanged()
                .flatMapLatest { id -> if (id == null) flowOf(null) else sharing.waiting(id) }
                .collect { post -> showPublication(post?.phase) }
        }

        viewModelScope.launch {
            reviewRepository.changes.filterIsInstance<PostChange.Withdrawn>().collect { change ->
                withdrawn = change.id
                mutableUiState.update { state -> state.copy(myReview = state.myReview?.withoutPost(withdrawn)) }
            }
        }

        viewModelScope.launch {
            chapterRepository.finishedEdition(novelId).collect { finished ->
                mutableUiState.update { it.copy(finishedLocally = finished) }
            }
        }

        viewModelScope.launch {
            reviewRepository.restrictions.collect { change ->
                // The read in flight may still hold the reviews of the member just restricted.
                request?.cancel()

                if (change.active) mutableUiState.update { it.withoutReviewsOf(change.memberId) }

                load()
            }
        }

        load()
    }

    fun onAction(action: ReviewsAction) {
        val current = mutableUiState.value

        when (action) {
            ReviewsAction.Retry, ReviewsAction.Returned -> load()
            ReviewsAction.ReloadCurrent -> load(replaceDraft = true)
            ReviewsAction.LoadMore -> loadMore()
            is ReviewsAction.Rate -> write(ReviewDraft(current.myReview?.id, action.rating, current.myBody))
            is ReviewsAction.ChangeBody -> write(ReviewDraft(current.myReview?.id, current.myRating, action.body))
            ReviewsAction.Save -> saveMyReview()
            ReviewsAction.Publish -> publishMyReview(current)
            ReviewsAction.Delete -> deleteMyReview(current)
            is ReviewsAction.FinishDeletion -> if (!current.isSaving) deletions.resolve(action.noticeId, action.undo)
            ReviewsAction.AcknowledgeSave -> mutableUiState.update { it.copy(saved = false) }
        }
    }

    private fun write(edited: ReviewDraft) {
        val current = mutableUiState.value

        if (!current.writable) return

        val draft = edited.takeUnless { it.repeats(current.myReview) }

        drafts?.save(draftName, ReviewDraft.serializer(), draft)
        mutableUiState.update { it.copy(draft = draft, rejected = false, formError = null) }
    }

    private fun load(replaceDraft: Boolean = false) {
        val state = mutableUiState.value

        if (state.busy || (state.isLoading && request?.isActive == true)) return

        request?.cancel()
        mutableUiState.update { it.reloading(replaceDraft) }
        request = viewModelScope.launch {
            opening.join()

            val summary = async { reviewRepository.getSummary(novelId) }
            val mine = async { reviewRepository.getMyReview(novelId) }
            val page = readShown()
            val personal = mine.await()
            val aggregate = summary.await()
            val error = (page as? ApiResult.Error) ?: (
                personal as? ApiResult.Error)?.takeUnless { it.isMissingReview }

            if (page is ApiResult.Success && error == null) {
                nextPage = page.data.page + 1

                val review = personal.dataOrNull()?.withoutPost(withdrawn)

                mutableUiState.update { it.loaded(page.data, aggregate.dataOrNull(), review, replaceDraft) }

                if (!mutableUiState.value.dirty) drafts?.clear(draftName)
            } else if (error != null) {
                mutableUiState.update { it.copy(isLoading = false, error = error.toUiText(),
                    connectionFailed = error.isConnectionFailure) }
            }
        }
    }

    private fun loadMore() {
        if (!mutableUiState.value.canLoadMore || request?.isActive == true) return

        mutableUiState.update { it.copy(isLoadingMore = true, pageError = null) }
        request = viewModelScope.launch {
            when (val page = reviewRepository.getReviews(novelId, page = nextPage)) {
                is ApiResult.Error -> mutableUiState.update { it.copy(isLoadingMore = false,
                    pageError = page.toUiText()) }
                is ApiResult.Success -> {
                    nextPage += 1
                    mutableUiState.update { it.nextPageLoaded(page.data) }
                }
            }
        }
    }

    private fun saveMyReview() {
        val current = mutableUiState.value

        if (!current.canSave) return

        startWrite()
        viewModelScope.launch {
            val body = current.myBody.trim().ifBlank { null }
            val result = reviewRepository.upsertMyReview(novelId, current.myReview?.id, current.myRating, body)

            when (result) {
                is ApiResult.Error -> mutableUiState.update { it.refused(result) }
                is ApiResult.Success -> {
                    mutableUiState.update { it.copy(myReview = result.data.withoutPost(withdrawn), draft = null) }
                    finishWrite()
                }
            }
        }
    }

    private fun publishMyReview(current: ReviewsUiState) {
        val review = current.shareable ?: return

        if (!current.hasLoaded || current.publishing || review.postId != null) return

        mutableUiState.update { it.copy(publication = OutboxPhase.Queued) }
        viewModelScope.launch {
            sharing.publish(review.id)

            // It can already have left the outbox again, too fast for the phases followed above.
            showPublication(sharing.waiting(review.id).first()?.phase)
        }
    }

    /** A publication that left the outbox is in the feed, or was given up there: the review then says which. */
    private suspend fun showPublication(phase: OutboxPhase?) {
        if (phase == null && mutableUiState.value.publication != null) {
            request?.join()

            val shown = mutableUiState.value.myReview
            val fresh = reviewRepository.getMyReview(novelId).dataOrNull()?.withoutPost(withdrawn)

            fresh?.let { mutableUiState.update { state -> state.republished(shown, fresh) } }
        }

        mutableUiState.update { it.copy(publication = phase) }
    }

    private fun deleteMyReview(current: ReviewsUiState) {
        val review = current.myReview ?: return

        if (!current.canDelete) return

        request?.cancel()
        mutableUiState.update { it.copy(isLoadingMore = false, formError = null) }
        deletions.stage(review.id, UiText.Resource(R.string.feed_review_deleted_message)) {
            startWrite()

            when (val result = reviewRepository.deleteMyReview(novelId, review.id)) {
                is ApiResult.Error -> mutableUiState.update { it.refused(result) }
                is ApiResult.Success -> {
                    sharing.forget(review.id)

                    mutableUiState.update { it.withoutMyReview(review, result.data) }
                    finishWrite()
                }
            }
        }
    }

    private fun startWrite() {
        request?.cancel()
        mutableUiState.update { it.copy(isSaving = true, isLoadingMore = false, formError = null) }
    }

    private suspend fun finishWrite() = coroutineScope {
        drafts?.clear(draftName)

        val summary = async { reviewRepository.getSummary(novelId) }
        val page = readShown()
        val aggregate = summary.await()

        if (page is ApiResult.Success) nextPage = page.data.page + 1

        mutableUiState.update { state ->
            val fresh = page.dataOrNull()?.let { state.firstPageReloaded(it) } ?: state
            fresh.copy(summary = aggregate.dataOrNull() ?: state.summary, isSaving = false, saved = true)
        }
    }

    /**
     * Reads again the reviews the list shows, at least a page, as one page: a return or a write keeps the place of a
     * reader far down the list.
     */
    private suspend fun readShown(): ApiResult<PageResponseReviewResponse> {
        val state = mutableUiState.value
        val shown = ListSlice(state.reviews, nextPage.takeUnless { state.endReached })
        var last: PageResponseReviewResponse? = null
        val read = readAgain(ReviewResponse::id, { index: Int? ->
            reviewRepository.getReviews(novelId, page = index ?: FIRST_PAGE).map { page ->
                last = page
                ListSlice(page.content, (page.page + 1).takeUnless { page.isLastPage })
            }
        }) { rows -> rows.size >= shown.items.size.coerceAtMost(READ_AGAIN_ROWS) }

        return read.map { slice ->
            val rows = slice.over(shown, ReviewResponse::id) { count -> count / REVIEWS_PER_PAGE }
            val end = requireNotNull(last)

            end.copy(content = rows.items, page = rows.cursor?.minus(1) ?: end.page)
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val handle = createSavedStateHandle()
                val route = handle.toRoute<ReviewsRoute>()
                handle[EDITOR_ROUTE] = route.edit

                val container = appContainer()

                ReviewsViewModel(route.novelId, container.reviewRepository, ReviewSharing(container.composer.outbox),
                    container.composer.localDrafts.open(), container.database.chapterRepository, handle)
            }
        }
    }
}
