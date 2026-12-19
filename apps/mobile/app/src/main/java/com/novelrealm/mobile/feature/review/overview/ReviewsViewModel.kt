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
import java.util.UUID
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.review.isMissingReview
import com.novelrealm.mobile.core.data.review.ReviewRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.HttpMessagePolicy.ServerUnavailable
import com.novelrealm.mobile.core.network.isConnectionFailure
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.isTransient
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val FIRST_PAGE = 0
private const val SHARE_KEY = "review-share-key"
private const val SHARE_REVIEW = "review-share-source"
private const val EDITOR_ROUTE = "review-editor-route"

private fun SavedStateHandle.reviewLoaded(review: ReviewResponse?, replaceDraft: Boolean) {
    if (review?.postId != null || review?.id != get<Long>(SHARE_REVIEW)) remove<String>(SHARE_KEY)

    if (replaceDraft) reviewDraft = null
}

class ReviewsViewModel(
    private val novelId: Long,
    private val reviewRepository: ReviewRepository,
    private val savedState: SavedStateHandle,
    chapterRepository: ChapterRepository,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(ReviewsUiState(editorRoute = savedState[EDITOR_ROUTE] ?: false,
        draft = savedState.reviewDraft))
    val uiState: StateFlow<ReviewsUiState> = mutableUiState.asStateFlow()
    private val deletions = DeferredCommits<Long>(viewModelScope) { pending ->
        mutableUiState.update { it.copy(deleting = pending) }
    }

    private var nextPage = FIRST_PAGE
    private var request: Job? = null

    private var withdrawn: Long? = null

    init {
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

        load()
    }

    fun onAction(action: ReviewsAction) {
        val current = mutableUiState.value

        when (action) {
            ReviewsAction.Retry, ReviewsAction.Returned -> load()
            ReviewsAction.ReloadCurrent -> load(replaceDraft = true)
            ReviewsAction.LoadMore -> loadMore()
            is ReviewsAction.Rate -> setDraft(ReviewDraft(current.myReview?.id, action.rating, current.myBody))
            is ReviewsAction.ChangeBody -> setDraft(ReviewDraft(current.myReview?.id, current.myRating, action.body))
            ReviewsAction.Save -> saveMyReview()
            ReviewsAction.Publish -> publishMyReview(current)
            ReviewsAction.Delete -> deleteMyReview(current)
            is ReviewsAction.FinishDeletion -> if (!current.isSaving) deletions.resolve(action.noticeId, action.undo)
            ReviewsAction.DiscardDraft -> setDraft(null)
            ReviewsAction.AcknowledgeSave -> mutableUiState.update { it.copy(saved = false) }
        }
    }

    private fun setDraft(draft: ReviewDraft?) {
        if (draft != null && !mutableUiState.value.writable) return

        savedState.reviewDraft = draft
        mutableUiState.update { it.copy(draft = draft, rejected = false, formError = null) }
    }

    private fun load(replaceDraft: Boolean = false) {
        val state = mutableUiState.value

        if (state.busy || (state.isLoading && request?.isActive == true)) return

        request?.cancel()
        mutableUiState.update { it.reloading(replaceDraft) }
        request = viewModelScope.launch {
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

                savedState.reviewLoaded(review, replaceDraft)
                mutableUiState.update { it.loaded(page.data, aggregate.dataOrNull(), review, replaceDraft) }
            } else if (error != null) {
                mutableUiState.update { it.copy(isLoading = false, error = error.toUiText(ServerUnavailable),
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
                    pageError = page.toUiText(ServerUnavailable)) }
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
                is ApiResult.Error -> failWrite(result)
                is ApiResult.Success -> {
                    mutableUiState.update { it.copy(myReview = result.data.withoutPost(withdrawn), draft = null) }
                    finishWrite()
                }
            }
        }
    }

    private fun publishMyReview(current: ReviewsUiState) {
        val review = current.shareable ?: return

        if (!current.writable || review.postId != null) return

        request?.cancel()

        savedState[SHARE_REVIEW] = review.id

        val key = savedState.get<String>(SHARE_KEY) ?: UUID.randomUUID().toString().also { savedState[SHARE_KEY] = it }
        mutableUiState.update { it.copy(publishing = true, isLoadingMore = false, publishFailed = false) }

        viewModelScope.launch {
            val result = reviewRepository.share(novelId, review, key)

            if (result !is ApiResult.Error || !result.isTransient) savedState.remove<String>(SHARE_KEY)

            val linked = (result.dataOrNull() ?: review).withoutPost(withdrawn)
            mutableUiState.update { it.copy(myReview = linked, publishing = false,
                publishFailed = result is ApiResult.Error) }
        }
    }

    private fun deleteMyReview(current: ReviewsUiState) {
        val review = current.myReview ?: return

        if (!current.writable) return

        request?.cancel()
        mutableUiState.update { it.copy(isLoadingMore = false, formError = null) }
        deletions.stage(review.id, UiText.Resource(R.string.feed_review_deleted_message)) {
            startWrite()

            when (val result = reviewRepository.deleteMyReview(novelId, review.id)) {
                is ApiResult.Error -> failWrite(result)
                is ApiResult.Success -> {
                    savedState.remove<String>(SHARE_KEY)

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

    private fun failWrite(error: ApiResult.Error) {
        val conflict = error.reason == "REQUEST_CONFLICT"
        mutableUiState.update { it.copy(isSaving = false, rejected = conflict,
            formError = if (conflict) null else error.toUiText(ServerUnavailable)) }
    }

    private suspend fun finishWrite() = coroutineScope {
        savedState.reviewDraft = mutableUiState.value.draft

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
     * Reads again every page the list holds, at least the first, as one page: a return or a write keeps the place of
     * a reader far down the list.
     */
    private suspend fun readShown(): ApiResult<PageResponseReviewResponse> {
        val reviews = mutableListOf<ReviewResponse>()
        var index = FIRST_PAGE

        while (true) {
            val page = when (val result = reviewRepository.getReviews(novelId, page = index)) {
                is ApiResult.Error -> return result
                is ApiResult.Success -> result.data
            }

            reviews += page.content
            index += 1

            if (index >= nextPage || page.isLastPage) {
                return ApiResult.Success(page.copy(content = reviews.distinctBy { it.id }))
            }
        }
    }

    companion object {
        val Factory = factory()

        fun factory(id: Long? = null): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val handle = createSavedStateHandle()
                val route = if (id == null) handle.toRoute<ReviewsRoute>() else ReviewsRoute(id)
                handle[EDITOR_ROUTE] = route.edit

                val container = appContainer()

                ReviewsViewModel(route.novelId, container.reviewRepository, handle,
                    container.database.chapterRepository)
            }
        }
    }
}
