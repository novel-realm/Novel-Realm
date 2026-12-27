package com.novelrealm.mobile.feature.review.overview

import com.novelrealm.client.model.UpsertReviewRequest
import com.novelrealm.mobile.core.data.review.reviewResponse
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal class ReviewsUiStateTest : ReviewsViewModelTestBase() {
    @Test
    fun theUserReviewFillsTheForm() = runTest {
        mine = reviewResponse(id = 9L, userId = USER_ID, rating = RATING, body = "Superbe")

        val form = viewModel().uiState.value

        assertEquals(RATING, form.myRating)
        assertEquals("Superbe", form.myBody)
        assertEquals(mine, form.myReview)
        assertTrue(form.canSave)
    }

    @Test
    fun savingSendsTheTrimmedCommentAndPublishesTheReview() = runTest {
        val viewModel = viewModel()

        viewModel.onAction(ReviewsAction.Rate(RATING))
        viewModel.onAction(ReviewsAction.ChangeBody("   "))
        viewModel.onAction(ReviewsAction.Save)

        assertEquals(UpsertReviewRequest(rating = RATING, body = null, expectedReviewId = 0L), upserted)
        assertEquals(mine, viewModel.uiState.value.shareable)
        assertTrue(viewModel.uiState.value.saved)
    }

    @Test
    fun aSpoilerSurvivesEditingAndReopeningAndIsAttachedOnlyAfterSaving() = runTest {
        val editor = viewModel()

        editor.onAction(ReviewsAction.ToggleSpoiler)
        editor.onAction(ReviewsAction.Rate(RATING))
        editor.onAction(ReviewsAction.ChangeBody(" The ending "))

        val restored = viewModel()
        assertTrue(restored.uiState.value.mySpoiler)
        assertNull(restored.uiState.value.shareable)
        restored.onAction(ReviewsAction.Save)

        assertEquals(UpsertReviewRequest(RATING, "The ending", 0L, true), upserted)
        assertEquals(true, restored.uiState.value.shareable?.spoiler)
        assertFalse(restored.uiState.value.dirty)
    }

    @Test
    fun changingOnlyTheMarkCanBeRevertedOrSaved() = runTest {
        mine = reviewResponse(id = 9L, userId = USER_ID, rating = RATING, body = "Ending").copy(spoiler = true)

        val editor = viewModel()
        assertTrue(editor.uiState.value.mySpoiler)
        editor.onAction(ReviewsAction.ToggleSpoiler)
        assertTrue(editor.uiState.value.dirty)

        editor.onAction(ReviewsAction.ToggleSpoiler)
        assertFalse(editor.uiState.value.dirty)
        editor.onAction(ReviewsAction.ToggleSpoiler)
        editor.onAction(ReviewsAction.Save)
        assertEquals(UpsertReviewRequest(RATING, "Ending", 9L, false), upserted)
        assertFalse(editor.uiState.value.mySpoiler)
    }

    @Test
    fun editingTheWordsAlonePreservesTheServerMark() = runTest {
        mine = reviewResponse(id = 9L, userId = USER_ID, rating = RATING, body = "Ending").copy(spoiler = true)

        val editor = viewModel()
        editor.onAction(ReviewsAction.ChangeBody("New ending"))
        editor.onAction(ReviewsAction.ToggleSpoiler)
        editor.onAction(ReviewsAction.ToggleSpoiler)
        editor.onAction(ReviewsAction.Save)

        assertEquals(UpsertReviewRequest(RATING, "New ending", 9L), upserted)
        assertTrue(editor.uiState.value.mySpoiler)
    }

    @Test
    fun noRatingSavesNothing() = runTest {
        val viewModel = viewModel()

        viewModel.onAction(ReviewsAction.Save)

        assertNull(upserted)
    }

    @Test
    fun whatWasWrittenSurvivesTheEditorAndTheAppUntilItIsSaved() = runTest {
        mine = reviewResponse(id = 9L, userId = USER_ID, rating = RATING, body = "Original")

        viewModel().onAction(ReviewsAction.ChangeBody("Brouillon"))

        val reopened = viewModel()
        assertEquals("Brouillon", reopened.uiState.value.myBody)
        assertEquals("Original", reopened.uiState.value.myReview?.body)
        assertEquals(mine, reopened.uiState.value.shareable)

        reopened.onAction(ReviewsAction.Save)

        assertEquals("Brouillon", mine?.body)
        assertFalse(viewModel().uiState.value.dirty)
    }

    @Test
    fun aDraftBackToThePublishedReviewLeavesNothingToKeep() = runTest {
        mine = reviewResponse(id = 9L, userId = USER_ID, rating = RATING, body = "Original")

        val model = viewModel()
        model.onAction(ReviewsAction.ChangeBody("Original, repris"))
        model.onAction(ReviewsAction.ChangeBody("Original"))

        assertFalse(model.uiState.value.dirty)
        assertFalse(viewModel().uiState.value.dirty)
    }

    @Test
    fun aDraftTheServerAlreadyHasAfterALostAnswerIsForgotten() = runTest {
        val model = viewModel()
        val save = reviewApi.onUpsert
        reviewApi.onUpsert = { body ->
            save(body)

            throw java.io.IOException("lost answer")
        }

        model.onAction(ReviewsAction.Rate(RATING))
        model.onAction(ReviewsAction.ChangeBody("Enregistré "))
        model.onAction(ReviewsAction.Save)
        assertEquals("Enregistré ", model.uiState.value.myBody)

        model.onAction(ReviewsAction.Returned)

        assertFalse(model.uiState.value.dirty)
        assertFalse(model.uiState.value.draftConflict)
        assertFalse(viewModel().uiState.value.dirty)
    }
}
