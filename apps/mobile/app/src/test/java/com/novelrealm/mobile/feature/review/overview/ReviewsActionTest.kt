package com.novelrealm.mobile.feature.review.overview

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.publication.PostChange
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.review.FakeReviewApi
import com.novelrealm.mobile.core.data.review.ReviewRepository
import com.novelrealm.mobile.core.data.review.reviewPage
import com.novelrealm.mobile.core.data.review.reviewResponse
import com.novelrealm.mobile.core.data.review.reviewSummaryResponse
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class ReviewsActionTest {
    @get:Rule val main = MainDispatcherRule()
    private val changes = MutableSharedFlow<PostChange>()
    private var mine = reviewResponse(id = 9L, userId = 7L, rating = 4)
    private val reviewApi = FakeReviewApi().apply {
        onList = { reviewPage(listOf(mine)) }
        onSummary = { reviewSummaryResponse(1) }
        onMyReview = { mine }
    }

    private suspend fun viewModel(handle: SavedStateHandle = SavedStateHandle(),
        share: suspend (String, Long) -> ApiResult<Long> = { _, _ -> error("Unexpected post") }) =
        ReviewsViewModel(1L, ReviewRepository(reviewApi, share, changes), handle,
            ChapterRepository(DatabaseFixture.open().handler))

    private fun ReviewsViewModel.resolveDeletion(undo: Boolean) {
        onAction(ReviewsAction.FinishDeletion(uiState.value.deleting.single().notice.id, undo))
    }

    @Test
    fun undoLeavesTheOriginalReviewAndItsPublicationAlone() = runTest {
        val original = mine.copy(postId = 85L)
        mine = original
        reviewApi.onDeleteMine = { error("Undo must not reach the server") }

        val model = viewModel()
        model.onAction(ReviewsAction.Delete)

        val pending = model.uiState.value.deleting.single()
        assertNull(model.uiState.value.shareable)
        assertEquals(original, mine)

        model.resolveDeletion(undo = true)
        model.onAction(ReviewsAction.FinishDeletion(pending.notice.id, false))
        assertEquals(original, model.uiState.value.shareable)
        assertEquals(original, mine)
    }

    @Test
    fun aFailedRemovalBringsTheOriginalReviewBack() = runTest {
        val model = viewModel()
        reviewApi.onDeleteMine = { throw java.io.IOException("offline") }
        model.onAction(ReviewsAction.Delete)
        model.resolveDeletion(undo = false)

        assertEquals(mine, model.uiState.value.shareable)
        assertNotNull(model.uiState.value.formError)
    }

    @Test
    fun anExistingPostIsOpenedEvenWhenAnotherDeviceSharedTheReviewFirst() = runTest {
        var attempts = 0
        val model = viewModel { _, id ->
            attempts++
            assertEquals(9L, id)
            mine = mine.copy(postId = 86L, body = "From elsewhere")
            ApiResult.Error(409, "Conflict", reason = "REVIEW_ALREADY_POSTED")
        }

        model.onAction(ReviewsAction.Publish)
        model.onAction(ReviewsAction.Publish)
        assertEquals(1, attempts)
        assertEquals("From elsewhere", model.uiState.value.myBody)
        assertEquals(86L, model.uiState.value.shareable?.postId)
        assertEquals(86L, viewModel().uiState.value.shareable?.postId)
    }

    @Test
    fun theLastPostSlotCanHaveBeenUsedToShareThisReview() = runTest {
        val model = viewModel { _, _ ->
            mine = mine.copy(postId = 86L)
            ApiResult.Error(429, "Limit", reason = "POST_DAILY_LIMIT")
        }

        model.onAction(ReviewsAction.Publish)

        assertEquals(86L, model.uiState.value.shareable?.postId)
        assertFalse(model.uiState.value.publishFailed)
    }

    @Test
    fun hittingTheQuotaCannotLinkAReplacementReviewOrInventAPost() = runTest {
        val limit = ApiResult.Error(429, "Limit", reason = "POST_DAILY_LIMIT")
        val reviews = ReviewRepository(reviewApi, { _, _ -> limit })
        val original = mine

        assertEquals(limit, reviews.share(1L, original, "first"))

        mine = original.copy(id = 12L, postId = 86L)
        assertEquals(limit, reviews.share(1L, original, "second"))
    }

    @Test
    fun removingThePostEnablesANewShareWithAFreshKey() = runTest {
        val keys = mutableListOf<String>()
        val model = viewModel { key, _ ->
            keys += key

            if (keys.size == 1) ApiResult.Error(null, "lost response") else ApiResult.Success(85L)
        }

        model.onAction(ReviewsAction.Publish)
        model.onAction(ReviewsAction.Publish)
        assertEquals(85L, model.uiState.value.shareable?.postId)
        model.onAction(ReviewsAction.Returned)
        assertNull(model.uiState.value.shareable?.postId)
        model.onAction(ReviewsAction.Publish)
        assertEquals(keys[0], keys[1])
        assertEquals(2, keys.distinct().size)
    }

    @Test
    fun aLostResponseSurvivesRecreationUntilTheServerReportsThePost() = runTest {
        val handle = SavedStateHandle()
        val keys = mutableListOf<String>()
        val publish: suspend (String, Long) -> ApiResult<Long> = { key, _ ->
            keys += key
            ApiResult.Error(null, "lost response")
        }

        viewModel(handle, publish).onAction(ReviewsAction.Publish)

        val restored = viewModel(handle, publish)
        restored.onAction(ReviewsAction.Publish)
        assertEquals(keys[0], keys[1])

        mine = mine.copy(postId = 11L)
        restored.onAction(ReviewsAction.Returned)
        mine = mine.copy(postId = null)
        restored.onAction(ReviewsAction.Returned)
        restored.onAction(ReviewsAction.Publish)
        assertEquals(2, keys.distinct().size)
    }

    private fun missing() = HttpException(Response.error<Any>(HTTP_NOT_FOUND, "".toResponseBody()))

    @Test
    fun aLostDeletionResponseIsReconciledWithoutRepeatingTheDelete() = runTest {
        val model = viewModel()
        var attempts = 0
        reviewApi.onDeleteMine = {
            attempts++
            reviewApi.onMyReview = { throw missing() }
            reviewApi.onList = { reviewPage() }

            throw java.io.IOException("lost reply")
        }

        model.onAction(ReviewsAction.Delete)
        model.resolveDeletion(undo = false)
        assertEquals(1, attempts)
        assertNull(model.uiState.value.myReview)
        assertNull(model.uiState.value.formError)
    }

    @Test
    fun aReplacementOnAnotherDeviceIsKeptWhenTheExpectedIdNoLongerExists() = runTest {
        val model = viewModel()
        val replacement = mine.copy(id = 12L, body = "Replacement", postId = 18L)
        reviewApi.onDeleteMine = {
            mine = replacement

            throw missing()
        }

        model.onAction(ReviewsAction.Delete)
        model.resolveDeletion(undo = false)
        assertEquals(replacement, model.uiState.value.shareable)
        assertEquals(replacement.body, model.uiState.value.myBody)
    }

    @Test
    fun aPostWithdrawalAlsoWinsOverAnOlderPageStillLoading() = runTest {
        mine = mine.copy(postId = 88L)

        val model = viewModel()
        val response = CompletableDeferred<Unit>()
        reviewApi.onMyReview = {
            response.await()
            mine
        }

        model.onAction(ReviewsAction.Returned)
        changes.emit(PostChange.Withdrawn(88L))
        assertEquals(mine.copy(postId = null), model.uiState.value.shareable)
        response.complete(Unit)
        assertEquals(mine.copy(postId = null), model.uiState.value.shareable)
    }

    @Test
    fun aLateUndoCannotCancelADeletionAlreadySent() = runTest {
        val model = viewModel()
        val response = CompletableDeferred<Unit>()
        reviewApi.onDeleteMine = { response.await() }

        model.onAction(ReviewsAction.Delete)
        model.resolveDeletion(undo = false)
        model.resolveDeletion(undo = true)
        assertEquals(1, model.uiState.value.deleting.size)
        response.complete(Unit)
        assertNull(model.uiState.value.myReview)
    }

    @Test
    fun aDraftCannotWriteOrDeleteTheReviewChosenByAMerge() = runTest {
        val handle = SavedStateHandle()
        val editor = viewModel(handle)
        editor.onAction(ReviewsAction.ChangeBody("Unfinished"))
        mine = mine.copy(id = 12L, body = "Kept", postId = 36L)
        editor.onAction(ReviewsAction.Returned)
        assertTrue(editor.uiState.value.draftConflict)
        assertEquals("Unfinished", editor.uiState.value.myBody)

        val recreated = viewModel(handle)
        recreated.onAction(ReviewsAction.Save)
        recreated.onAction(ReviewsAction.Delete)
        assertTrue(recreated.uiState.value.deleting.isEmpty())
        assertFalse(recreated.uiState.value.canSave)
        assertEquals("Unfinished", recreated.uiState.value.myBody)
        assertNull(recreated.uiState.value.shareable)

        recreated.onAction(ReviewsAction.ReloadCurrent)
        assertEquals(mine, recreated.uiState.value.shareable)
        assertEquals("Kept", recreated.uiState.value.myBody)
        assertFalse(viewModel(handle).uiState.value.dirty)
    }

    @Test
    fun aRejectedEditStaysReadableUntilTheRequestedReloadSucceeds() = runTest {
        val editor = viewModel()
        editor.onAction(ReviewsAction.ChangeBody("My edit"))

        val conflict = """{"code":"REQUEST_CONFLICT"}""".toResponseBody()
        reviewApi.onUpsert = { request ->
            assertEquals(9L, request.expectedReviewId)
            mine = mine.copy(id = 23L, body = "Newer")

            throw HttpException(Response.error<Any>(HTTP_CONFLICT, conflict))
        }

        editor.onAction(ReviewsAction.Save)
        assertTrue(editor.uiState.value.draftConflict)
        assertFalse(editor.uiState.value.canSave)
        reviewApi.onMyReview = { throw java.io.IOException("offline") }
        editor.onAction(ReviewsAction.ReloadCurrent)
        assertTrue(editor.uiState.value.draftConflict)
        assertNotNull(editor.uiState.value.error)
        assertEquals("My edit", editor.uiState.value.myBody)

        reviewApi.onMyReview = { mine }
        editor.onAction(ReviewsAction.ReloadCurrent)
        assertEquals(mine, editor.uiState.value.shareable)
        assertTrue(editor.uiState.value.canSave)
        assertFalse(editor.uiState.value.dirty)
    }

    @Test
    fun anUnpublishedDraftCannotReplaceAReviewThatAppearedDuringRecreation() = runTest {
        val handle = SavedStateHandle()
        reviewApi.onMyReview = { throw missing() }

        val editor = viewModel(handle)
        editor.onAction(ReviewsAction.Rate(5))
        editor.onAction(ReviewsAction.ChangeBody("Before merge"))
        reviewApi.onMyReview = { mine }

        val restored = viewModel(handle)
        assertTrue(restored.uiState.value.draftConflict)
        assertEquals("Before merge", restored.uiState.value.myBody)
        assertFalse(restored.uiState.value.canSave)
        restored.onAction(ReviewsAction.DiscardDraft)
        assertEquals(mine, restored.uiState.value.shareable)
    }
}
