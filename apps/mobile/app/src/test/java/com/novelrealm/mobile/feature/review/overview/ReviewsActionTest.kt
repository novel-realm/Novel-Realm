package com.novelrealm.mobile.feature.review.overview

import androidx.lifecycle.viewModelScope
import com.novelrealm.mobile.core.data.composer.LocalDraftStore
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.outbox.OutboxPhase
import com.novelrealm.mobile.core.data.outbox.PostFailure
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
import com.novelrealm.mobile.core.data.publication.PostChange
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.review.FakeReviewApi
import com.novelrealm.mobile.core.data.review.ReviewRepository
import com.novelrealm.mobile.core.data.review.ReviewSharing
import com.novelrealm.mobile.core.data.review.reviewOutbox
import com.novelrealm.mobile.core.data.review.reviewPage
import com.novelrealm.mobile.core.data.review.reviewResponse
import com.novelrealm.mobile.core.data.review.reviewSummaryResponse
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val TOO_MANY_REQUESTS = 429

class ReviewsActionTest {
    @get:Rule val main = MainDispatcherRule()
    @get:Rule val folder = TemporaryFolder()
    private val changes = MutableSharedFlow<PostChange>()
    private var mine = reviewResponse(id = 9L, userId = 7L, rating = 4)
    private val reviewApi = FakeReviewApi().apply {
        onList = { reviewPage(listOf(mine)) }
        onSummary = { reviewSummaryResponse(1) }
        onMyReview = { mine }
    }

    private val shared = PostDraft(reviewId = 9L)

    private val drafts by lazy {
        LocalDraftStore(CoroutineScope(main.dispatcher), { folder.root }) { 7L }.open()
    }

    private suspend fun viewModel(outbox: PostOutboxRepository = outbox { _, _ -> error("Unexpected post") }) =
        ReviewsViewModel(1L, ReviewRepository(reviewApi, changes), ReviewSharing(outbox), drafts,
            ChapterRepository(DatabaseFixture.open().handler))

    private fun outbox(publish: suspend (String, Long?) -> Long) = reviewOutbox(folder.root, main.dispatcher, publish)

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
        val outbox = outbox { _, id ->
            attempts++
            assertEquals(9L, id)
            mine = mine.copy(postId = 86L, body = "From elsewhere")

            throw refusal(HTTP_CONFLICT, "REVIEW_ALREADY_POSTED")
        }

        val model = viewModel(outbox)

        outbox.send(shared)
        assertEquals(1, attempts)
        assertEquals("From elsewhere", model.uiState.value.myBody)
        assertEquals(86L, model.uiState.value.shareable?.postId)
        assertNull(model.uiState.value.publication)
        assertTrue(outbox.posts.value.isEmpty())
    }

    @Test
    fun anEditSavedWhileThePublicationEndsKeepsItsWordsAndGetsItsPost() = runTest {
        val read = CompletableDeferred<Unit>()
        val outbox = outbox { _, _ ->
            val published = mine.copy(postId = 85L)
            reviewApi.onMyReview = {
                read.await()
                published
            }

            85L
        }

        val model = viewModel(outbox)

        reviewApi.onUpsert = { body -> mine.copy(body = body.body) }

        outbox.send(shared)
        model.onAction(ReviewsAction.ChangeBody("Newer words"))
        model.onAction(ReviewsAction.Save)
        read.complete(Unit)

        val review = model.uiState.value.shareable
        assertEquals("Newer words" to 85L, review?.body to review?.postId)
    }

    @Test
    fun aRefusedPublicationSaysWhyAndLeavesWithItsReview() = runTest {
        val outbox = outbox { _, _ -> throw refusal(TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS") }
        val model = viewModel(outbox)

        outbox.send(shared)

        val failure = (model.uiState.value.publication as OutboxPhase.Failed).reason as PostFailure.Request
        assertEquals(TOO_MANY_REQUESTS, failure.error.code)
        assertTrue(model.uiState.value.canDelete)

        reviewApi.onDeleteMine = {}
        model.onAction(ReviewsAction.Delete)
        model.resolveDeletion(undo = false)

        assertTrue(outbox.posts.value.isEmpty())
    }

    @Test
    fun theWordsWrittenWithAReviewStayInTheFilOnceTheReviewIsDeleted() = runTest {
        val outbox = outbox { _, _ -> throw refusal(TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS") }
        val model = viewModel(outbox)
        outbox.send(shared.copy(text = "Read it in one night"))

        reviewApi.onDeleteMine = {}
        model.onAction(ReviewsAction.Delete)
        model.resolveDeletion(undo = false)

        assertEquals("Read it in one night", outbox.posts.value.single().draft.text)
    }

    @Test
    fun aPublicationGoesOnOnceTheReviewsAreClosedAndShowsWhenTheyOpenAgain() = runTest {
        val answer = CompletableDeferred<Unit>()
        val outbox = outbox { _, _ ->
            answer.await()
            mine = mine.copy(postId = 85L)
            85L
        }

        val closed = viewModel(outbox)
        outbox.send(shared)
        closed.viewModelScope.cancel()

        val reopened = viewModel(outbox)
        assertTrue(reopened.uiState.value.publishing)
        assertFalse(reopened.uiState.value.canDelete)
        answer.complete(Unit)

        assertEquals(85L, reopened.uiState.value.shareable?.postId)
        assertFalse(reopened.uiState.value.publishing)
    }

    @Test
    fun aLostAnswerIsAskedAgainUnderItsKeyAfterARestartAndALaterShareTakesAnother() = runTest {
        val keys = mutableListOf<String>()
        val publish: suspend (String, Long?) -> Long = { key, _ ->
            keys += key

            if (keys.size == 1) throw java.io.IOException("lost answer")

            mine = mine.copy(postId = 85L)
            85L
        }

        outbox(publish).send(shared)

        val outbox = outbox(publish)
        val restored = viewModel(outbox)
        restored.onAction(ReviewsAction.RetryPublication)
        assertEquals(keys[0], keys[1])
        assertEquals(85L, restored.uiState.value.shareable?.postId)

        mine = mine.copy(postId = null)
        restored.onAction(ReviewsAction.Returned)
        outbox.send(PostDraft(reviewId = 9L))
        assertEquals(2, keys.distinct().size)
    }

    private fun refusal(status: Int, code: String) =
        HttpException(Response.error<Any>(status, """{"code":"$code"}""".toResponseBody()))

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
        val editor = viewModel()
        editor.onAction(ReviewsAction.ChangeBody("Unfinished"))
        mine = mine.copy(id = 12L, body = "Kept", postId = 36L)
        editor.onAction(ReviewsAction.Returned)
        assertTrue(editor.uiState.value.draftConflict)
        assertEquals("Unfinished", editor.uiState.value.myBody)

        val recreated = viewModel()
        recreated.onAction(ReviewsAction.Save)
        recreated.onAction(ReviewsAction.Delete)
        assertTrue(recreated.uiState.value.deleting.isEmpty())
        assertFalse(recreated.uiState.value.canSave)
        assertEquals("Unfinished", recreated.uiState.value.myBody)
        assertEquals(mine, recreated.uiState.value.shareable)

        recreated.onAction(ReviewsAction.ReloadCurrent)
        assertEquals(mine, recreated.uiState.value.shareable)
        assertEquals("Kept", recreated.uiState.value.myBody)
        assertFalse(viewModel().uiState.value.dirty)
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
        reviewApi.onMyReview = { throw missing() }

        val editor = viewModel()
        editor.onAction(ReviewsAction.Rate(5))
        editor.onAction(ReviewsAction.ChangeBody("Before merge"))
        reviewApi.onMyReview = { mine }

        val restored = viewModel()
        assertTrue(restored.uiState.value.draftConflict)
        assertEquals("Before merge", restored.uiState.value.myBody)
        assertFalse(restored.uiState.value.canSave)
        restored.onAction(ReviewsAction.ReloadCurrent)
        assertEquals(mine, restored.uiState.value.shareable)
    }
}
