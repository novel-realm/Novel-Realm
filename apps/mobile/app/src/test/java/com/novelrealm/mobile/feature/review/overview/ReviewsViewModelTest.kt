package com.novelrealm.mobile.feature.review.overview

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.novelrealm.client.model.ReviewResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.mobile.R
import com.novelrealm.client.model.UpsertReviewRequest
import com.novelrealm.mobile.core.data.account.Restriction
import com.novelrealm.mobile.core.data.account.RestrictionChange
import com.novelrealm.mobile.core.data.composer.LocalDraftStore
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.review.FakeReviewApi
import com.novelrealm.mobile.core.data.review.ReviewRepository
import com.novelrealm.mobile.core.data.review.ReviewSharing
import com.novelrealm.mobile.core.data.review.reviewOutbox
import com.novelrealm.mobile.core.data.review.reviewPage
import com.novelrealm.mobile.core.data.review.reviewResponse
import com.novelrealm.mobile.core.data.review.reviewSummaryResponse
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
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
import org.junit.rules.TemporaryFolder
import retrofit2.HttpException
import retrofit2.Response

private const val NOVEL_ID = 1L

private val FirstPage = (1L..2L).map { reviewResponse(id = it, userId = it + 100) }
private val SecondPage = listOf(reviewResponse(id = 3L, userId = 103L))

internal open class ReviewsViewModelTestBase {
    protected companion object {
        const val USER_ID = 7L
        const val RATING = 4
    }

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    protected var mine: ReviewResponse? = null
    protected var upserted: UpsertReviewRequest? = null
    private val drafts by lazy {
        LocalDraftStore(CoroutineScope(mainDispatcherRule.dispatcher), { folder.root }) { USER_ID }.open()
    }

    private val sharing by lazy {
        ReviewSharing(reviewOutbox(folder.root, mainDispatcherRule.dispatcher) { _, _ -> error("Unexpected post") })
    }

    protected val requestedPages = mutableListOf<Int>()

    /** Two pages of reviews, and the user's own review once there is one. */
    protected val reviewApi = FakeReviewApi().apply {
        onList = { page ->
            requestedPages += page
            reviewPage(reviews = if (page == 0) FirstPage else SecondPage, number = page, pages = 2)
        }

        onSummary = { reviewSummaryResponse(count = 3) }
        onMyReview = { mine ?: throw HttpException(Response.error<Any>(HTTP_NOT_FOUND, "".toResponseBody())) }
        onUpsert = { body ->
            upserted = body
            reviewResponse(id = 9L, userId = USER_ID, rating = body.rating, body = body.body)
                .copy(spoiler = body.spoiler ?: mine?.spoiler ?: false).also { mine = it }
        }

        onDeleteMine = { mine = null }
    }

    protected fun viewModel(repository: ReviewRepository = ReviewRepository(reviewApi)) =
        ReviewsViewModel(SavedStateHandle(mapOf("novelId" to NOVEL_ID)), repository, sharing, drafts)
}

internal class ReviewsViewModelTest : ReviewsViewModelTestBase() {
    @Test
    fun aMuteSetOrLiftedOverTheListReadsTheReviewsAgain() = runTest {
        val restrictions = MutableSharedFlow<RestrictionChange>()
        val model = viewModel(repository = ReviewRepository(reviewApi, restrictions = restrictions))
        val silenced = FirstPage.first()

        for ((muted, readable) in listOf(true to FirstPage - silenced, false to FirstPage)) {
            reviewApi.onList = { reviewPage(reviews = readable, number = 0, pages = 1) }
            restrictions.emit(RestrictionChange(silenced.userId, Restriction.Mute, active = muted))

            assertEquals(readable, model.uiState.value.reviews)
        }
    }

    @Test
    fun aReportedReviewLeavesTheListAtOnceAndTheReviewsAreReadAgain() = runTest {
        val changes = MutableSharedFlow<PostChange>()
        val model = viewModel(repository = ReviewRepository(reviewApi, changes = changes))
        val reported = FirstPage.first()
        reviewApi.onList = { page ->
            requestedPages += page

            throw IOException("offline")
        }

        changes.emit(PostChange.ReviewReported(reported.id))
        assertEquals(FirstPage - reported, model.uiState.value.reviews)

        reviewApi.onList = { reviewPage(reviews = FirstPage - reported, number = 0, pages = 1) }
        model.onAction(ReviewsAction.Returned)

        assertEquals(FirstPage - reported, model.uiState.value.reviews)
        assertEquals(listOf(0, 0), requestedPages)
    }

    @Test
    fun anOlderReviewsSummaryLeavesEachReviewItsOwnMark() = runTest {
        val marked = FirstPage.first().copy(spoiler = true)
        reviewApi.onList = { reviewPage(reviews = listOf(marked), number = 0, pages = 1) }
        reviewApi.onSummary = { Json.decodeFromString("""{"average":4.0,"count":3,"distribution":{}}""") }

        val state = viewModel().uiState.value

        assertEquals(3L, state.summary?.count)
        assertTrue(state.reviews.single().spoiler)
    }

    @Test
    fun loadShowsTheFirstPageAndAnEmptyFormWhileTheUserHasNoReview() = runTest {
        viewModel().uiState.test {
            val loaded = awaitItem()

            assertFalse(loaded.isLoading)
            assertEquals(FirstPage, loaded.reviews)
            assertNull(loaded.myReview)
            assertEquals(0, loaded.myRating)
            assertEquals("", loaded.myBody)
            assertFalse(loaded.mySpoiler)
            assertFalse(loaded.canSave)
            assertFalse(loaded.endReached)
        }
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

    private fun ReviewsViewModel.resolveDeletion(undo: Boolean) {
        onAction(ReviewsAction.FinishDeletion(uiState.value.deleting.single().notice.id, undo))
    }

    @Test
    fun withdrawingKeepsAnUnpublishedDraft() = runTest {
        mine = reviewResponse(id = 9L, userId = USER_ID, rating = RATING, body = "Superbe")

        val detached = mutableListOf<PostChange>()
        val repository = ReviewRepository(reviewApi) { detached += it }
        val viewModel = viewModel(repository = repository)

        viewModel.onAction(ReviewsAction.Delete)
        assertTrue(detached.isEmpty())
        viewModel.resolveDeletion(undo = false)

        val draft = viewModel.uiState.value

        assertEquals(RATING, draft.myRating)
        assertEquals("Superbe", draft.myBody)
        assertNull(draft.myReview)
        assertTrue(draft.canSave)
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
    fun theAverageReadHereReachesThePageOfTheNovel() = runTest {
        val rated = mutableListOf<Pair<Long, Long>>()
        val repository = ReviewRepository(reviewApi, rated = { novel, summary ->
            rated += novel to summary.count
        })

        viewModel(repository = repository)

        assertEquals(listOf(NOVEL_ID to 3L), rated)
    }

    @Test
    fun aReturnFarDownReadsASettledNumberOfReviewsAgainAndKeepsTheOnesUnder() = runTest {
        reviewApi.onList = { page ->
            requestedPages += page
            reviewPage(reviews = (1L..10L).map { reviewResponse(id = page * 10 + it, userId = page * 10 + it) },
                number = page, pages = 9)
        }

        val model = viewModel()
        repeat(7) { model.onAction(ReviewsAction.LoadMore) }

        val shown = model.uiState.value.reviews
        requestedPages.clear()
        model.onAction(ReviewsAction.Returned)

        assertEquals(80, shown.size)
        assertEquals((0..5).toList(), requestedPages)
        assertEquals(shown, model.uiState.value.reviews)

        model.onAction(ReviewsAction.LoadMore)

        assertEquals(8, requestedPages.last())
        assertEquals(90, model.uiState.value.reviews.size)
        assertTrue(model.uiState.value.endReached)
    }
}
