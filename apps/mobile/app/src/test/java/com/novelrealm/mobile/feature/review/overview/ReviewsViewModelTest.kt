package com.novelrealm.mobile.feature.review.overview

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.novelrealm.client.model.ReviewResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.mobile.R
import com.novelrealm.client.model.UpsertReviewRequest
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.link.LinkRepository
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.review.FakeReviewApi
import com.novelrealm.mobile.core.data.review.ReviewRepository
import com.novelrealm.mobile.core.data.review.reviewPage
import com.novelrealm.mobile.core.data.review.reviewResponse
import com.novelrealm.mobile.core.data.review.reviewSummaryResponse
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.database.SEED_TIME
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

private const val NOVEL_ID = 1L
private const val USER_ID = 7L
private const val RATING = 4

private val FirstPage = (1L..2L).map { reviewResponse(id = it, userId = it + 100) }
private val SecondPage = listOf(reviewResponse(id = 3L, userId = 103L))

class ReviewsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private var mine: ReviewResponse? = null
    private var upserted: UpsertReviewRequest? = null
    private val unexpectedShare: suspend (String, Long) -> ApiResult<Long> = { _, _ -> error("Unexpected post") }
    private val requestedPages = mutableListOf<Int>()

    /** Two pages of reviews, and the user's own review once there is one. */
    private val reviewApi = FakeReviewApi().apply {
        onList = { page ->
            requestedPages += page
            reviewPage(reviews = if (page == 0) FirstPage else SecondPage, number = page, pages = 2)
        }

        onSummary = { reviewSummaryResponse(count = 3) }
        onMyReview = { mine ?: throw HttpException(Response.error<Any>(HTTP_NOT_FOUND, "".toResponseBody())) }
        onUpsert = { body ->
            upserted = body
            reviewResponse(id = 9L, userId = USER_ID, rating = body.rating, body = body.body).also { mine = it }
        }

        onDeleteMine = { mine = null }
    }

    private suspend fun viewModel(handle: SavedStateHandle = SavedStateHandle(),
        repository: ReviewRepository = ReviewRepository(reviewApi, unexpectedShare)) =
        ReviewsViewModel(NOVEL_ID, repository, handle, ChapterRepository(DatabaseFixture.open().handler))

    @Test
    fun anOlderReviewsSummaryKeepsTheTextVeiled() = runTest {
        reviewApi.onSummary = { Json.decodeFromString("""{"average":4.0,"count":3,"distribution":{}}""") }

        val state = viewModel().uiState.value

        assertEquals(3L, state.summary?.count)
        assertFalse(state.showReviewText)
    }

    @Test
    fun aFinishedEditionOnThisPhoneOrAnotherDeviceRevealsTheReviews() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel()
        val chapters = fixture.chapters(novel.id, 2).map { it.id }
        val marks = ChapterRepository(fixture.handler)
        LinkRepository(fixture.handler).setNovelIds(novel.id, NOVEL_ID, 70)
        NovelRepository(fixture.handler).update(NovelUpdate(novel.id) { chapterListCompleteAt = SEED_TIME })

        val model = ReviewsViewModel(NOVEL_ID, ReviewRepository(reviewApi, unexpectedShare), SavedStateHandle(), marks)

        assertFalse(model.uiState.value.showReviewText)
        marks.setRead(chapters, true)
        assertTrue(model.uiState.value.showReviewText)
        marks.setRead(chapters, false)
        assertFalse(model.uiState.value.showReviewText)

        reviewApi.onSummary = { reviewSummaryResponse(count = 3).copy(reviewTextVisible = true) }
        model.onAction(ReviewsAction.Returned)
        assertTrue(model.uiState.value.showReviewText)
    }

    @Test
    fun loadShowsTheFirstPageAndAnEmptyFormWhileTheUserHasNoReview() = runTest {
        viewModel().uiState.test {
            val loaded = awaitItem()

            assertFalse(loaded.isLoading)
            assertEquals(FirstPage, loaded.reviews)
            assertNull(loaded.myReview)
            assertEquals(MyReviewForm(rating = 0, body = "", published = false, canSave = false), loaded.myReviewForm)
            assertFalse(loaded.endReached)
        }
    }

    @Test
    fun theUserReviewFillsTheForm() = runTest {
        mine = reviewResponse(id = 9L, userId = USER_ID, rating = RATING, body = "Superbe")

        val form = viewModel().uiState.value.myReviewForm

        assertEquals(MyReviewForm(rating = RATING, body = "Superbe", published = true, canSave = true), form)
    }

    @Test
    fun loadMoreAppendsTheNextPageUntilTheLast() = runTest {
        val viewModel = viewModel()

        viewModel.onAction(ReviewsAction.LoadMore)
        viewModel.onAction(ReviewsAction.LoadMore)

        assertEquals(FirstPage + SecondPage, viewModel.uiState.value.reviews)
        assertTrue(viewModel.uiState.value.endReached)
        assertEquals(listOf(0, 1), requestedPages)
    }

    @Test
    fun aReturnAndAPublicationKeepThePagesAlreadyShown() = runTest {
        val viewModel = viewModel()

        viewModel.onAction(ReviewsAction.LoadMore)
        viewModel.onAction(ReviewsAction.Returned)

        assertEquals(FirstPage + SecondPage, viewModel.uiState.value.reviews)
        assertTrue(viewModel.uiState.value.endReached)

        viewModel.onAction(ReviewsAction.Rate(RATING))
        viewModel.onAction(ReviewsAction.Save)

        assertEquals(FirstPage + SecondPage, viewModel.uiState.value.reviews)
        assertEquals(listOf(0, 1, 0, 1, 0, 1), requestedPages)
    }

    @Test
    fun savingSendsTheTrimmedCommentAndPublishesTheReview() = runTest {
        val viewModel = viewModel()

        viewModel.onAction(ReviewsAction.Rate(RATING))
        viewModel.onAction(ReviewsAction.ChangeBody("   "))
        viewModel.onAction(ReviewsAction.Save)

        assertEquals(UpsertReviewRequest(rating = RATING, body = null, expectedReviewId = 0L), upserted)
        assertTrue(viewModel.uiState.value.myReviewForm.published)
    }

    @Test
    fun noRatingSavesNothing() = runTest {
        val viewModel = viewModel()

        viewModel.onAction(ReviewsAction.Save)

        assertNull(upserted)
    }

    private fun ReviewsViewModel.resolveDeletion(undo: Boolean) {
        onAction(ReviewsAction.FinishDeletion(uiState.value.deleting.single().notice.id, undo))
    }

    @Test
    fun withdrawingKeepsAnUnpublishedDraft() = runTest {
        mine = reviewResponse(id = 9L, userId = USER_ID, rating = RATING, body = "Superbe")

        val detached = mutableListOf<PostChange>()
        val repository = ReviewRepository(reviewApi, unexpectedShare) { detached += it }
        val viewModel = viewModel(repository = repository)

        viewModel.onAction(ReviewsAction.Delete)
        assertTrue(detached.isEmpty())
        viewModel.resolveDeletion(undo = false)

        val draft = MyReviewForm(rating = RATING, body = "Superbe", published = false, canSave = true)
        assertEquals(draft, viewModel.uiState.value.myReviewForm)
        assertEquals(listOf(PostChange.Detached(SocialPostKind.REVIEW, 9L)), detached)
    }

    @Test
    fun theDockActionFollowsThePublishedReviewThroughWithdrawalAndPublication() = runTest {
        mine = reviewResponse(id = 9L, userId = USER_ID, rating = RATING, body = "Un avis")

        val model = viewModel()
        assertEquals(R.string.review_overview_edit_label, model.uiState.value.editButtonLabel)
        model.onAction(ReviewsAction.Delete)
        model.resolveDeletion(undo = false)
        assertEquals(R.string.review_overview_write_label, model.uiState.value.editButtonLabel)
        assertNull(mine)

        model.onAction(ReviewsAction.Save)

        assertEquals(R.string.review_overview_edit_label, model.uiState.value.editButtonLabel)
        assertEquals("Un avis", mine?.body)
    }

    @Test
    fun reopeningTheTabLeavesAWithdrawnReviewUnpublished() = runTest {
        mine = reviewResponse(id = 9L, userId = USER_ID, rating = RATING, body = "Un avis")

        val model = viewModel()
        model.onAction(ReviewsAction.Delete)
        model.resolveDeletion(undo = false)
        model.onAction(ReviewsAction.Retry)

        assertNull(mine)
        assertNull(upserted)
        assertEquals("Un avis", model.uiState.value.myBody)
        assertTrue(model.uiState.value.dirty)
    }

    @Test
    fun aRefusedPublicationKeepsTheDraftAndCanBeRetried() = runTest {
        val model = viewModel()
        val publish = reviewApi.onUpsert
        reviewApi.onUpsert = { throw java.io.IOException("offline") }
        model.onAction(ReviewsAction.Rate(RATING))
        model.onAction(ReviewsAction.ChangeBody("Un monde à découvrir"))
        model.onAction(ReviewsAction.Save)

        assertEquals("Un monde à découvrir", model.uiState.value.myBody)
        assertNotNull(model.uiState.value.formError)
        assertFalse(model.uiState.value.saved)

        reviewApi.onUpsert = publish
        model.onAction(ReviewsAction.Save)

        assertTrue(model.uiState.value.saved)
        assertEquals("Un monde à découvrir", mine?.body)
    }

    @Test
    fun aPaginationFailureKeepsTheVisibleReviewsAndRetriesTheSamePage() = runTest {
        val model = viewModel()
        val list = reviewApi.onList
        reviewApi.onList = { throw java.io.IOException("offline") }

        model.onAction(ReviewsAction.LoadMore)

        assertEquals(FirstPage, model.uiState.value.reviews)
        assertTrue(model.uiState.value.pageError != null)

        reviewApi.onList = list
        model.onAction(ReviewsAction.LoadMore)

        assertEquals(FirstPage + SecondPage, model.uiState.value.reviews)
        assertNull(model.uiState.value.pageError)
    }

    @Test
    fun leavingTheEditorWithoutSavingGoesBackToThePublishedReview() = runTest {
        val handle = SavedStateHandle()
        mine = reviewResponse(id = 9L, userId = USER_ID, rating = RATING, body = "Original")

        val model = viewModel(handle)
        model.onAction(ReviewsAction.Rate(1))
        model.onAction(ReviewsAction.DiscardDraft)

        assertFalse(model.uiState.value.dirty)
        assertEquals(RATING to "Original", model.uiState.value.let { it.myRating to it.myBody })
        assertFalse(handle.contains("draft-body"))
    }

    @Test
    fun aDraftSurvivesRecreationAndReloadOfAnExistingReview() = runTest {
        val handle = SavedStateHandle()
        mine = reviewResponse(id = 9L, userId = USER_ID, rating = RATING, body = "Original")

        val first = viewModel(handle)
        first.onAction(ReviewsAction.ChangeBody("Brouillon"))

        val recreated = viewModel(handle)
        recreated.onAction(ReviewsAction.Retry)

        assertEquals("Brouillon", recreated.uiState.value.myBody)
        assertEquals("Original", recreated.uiState.value.myReview?.body)
    }

}
