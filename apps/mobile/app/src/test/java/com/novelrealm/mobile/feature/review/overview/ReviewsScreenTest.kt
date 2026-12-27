package com.novelrealm.mobile.feature.review.overview

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.novelrealm.client.model.ReviewResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.review.FakeReviewApi
import com.novelrealm.mobile.core.data.review.ReviewRepository
import com.novelrealm.mobile.core.data.review.ReviewSharing
import com.novelrealm.mobile.core.data.review.reviewOutbox
import com.novelrealm.mobile.core.data.review.reviewPage
import com.novelrealm.mobile.core.data.review.reviewResponse
import com.novelrealm.mobile.core.data.review.reviewSummaryResponse
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ReviewsScreenTest {
    @get:Rule val screen = ScreenshotRule()
    @get:Rule val folder = TemporaryFolder()
    private val target = reviewResponse(42, 3, 4, "A perfect ending").copy(pseudo = "Reader")
    private var mine = reviewResponse(1, 7, 4, "My thoughts").copy(pseudo = "Mira")
    private val api = FakeReviewApi().apply {
        onMyReview = { mine }
        onUpsert = { body -> mine.copy(spoiler = body.spoiler ?: mine.spoiler).also { mine = it } }
        onList = { page ->
            val rows = if (page == 0) listOf(mine) + (2L..20L).map { reviewResponse(it, it + 10, 5) }
                else listOf(target)

            reviewPage(rows, page, 2).copy(totalElements = 21)
        }

        onSummary = { reviewSummaryResponse(count = 21).copy(novelAuthor = "Zogarth") }
    }

    @Test
    fun anAlertForARemovedReviewStopsSearchingAtTheLastPage() {
        val model = reviewsAt(target.id + 1)

        screen.show { ReviewsScreen(ReviewsNavigation({})) }
        screen.compose.waitForIdle()

        val page = model.uiState.value
        assertEquals(target, page.reviews.last())
        assertNull(page.arrival)
    }

    @Test
    fun scrollingPastAnAlertBeforeItsHighlightFadesStillLoadsTheNextPage() {
        val model = reviewsAt(mine.id)
        val compose = screen.compose
        compose.mainClock.autoAdvance = false
        screen.show { ReviewsScreen(ReviewsNavigation({})) }
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithText("My thoughts").assertIsDisplayed()

        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(20)
        compose.mainClock.advanceTimeBy(3_000)

        assertEquals(target, model.uiState.value.reviews.last())
        assertNull(model.uiState.value.arrival)
    }

    @Test
    fun openingAnAlertFindsTheReviewOnceAndSharingUsesTheLastSave() {
        val model = reviewsAt(target.id)
        var attached: Pair<ReviewResponse, String?>? = null
        screen.show { ReviewsScreen(ReviewsNavigation({}, share = { review, author -> attached = review to author })) }

        screen.compose.onNodeWithText("A perfect ending").assertIsDisplayed()
        screen.compose.mainClock.advanceTimeBy(3_000)
        assertNull(model.uiState.value.arrival)

        val edit = screen.compose.activity.getString(R.string.review_overview_edit_label)

        screen.compose.onNodeWithContentDescription(edit).performClick()
        button(R.string.feed_publish_to_feed_label).assertDoesNotExist()
        button(R.string.common_spoiler_label).performClick()
        button(R.string.review_editor_save_label).performClick()

        assertNull(attached)
        button(R.string.feed_publish_to_feed_label).performClick()
        assertEquals(mine.copy(spoiler = true) to "Zogarth", attached)
        assertNull(model.uiState.value.arrival)
    }

    private fun reviewsAt(id: Long): ReviewsViewModel {
        val outbox = reviewOutbox(folder.root, Dispatchers.Main) { _, _ -> error("Sharing opens the bubble") }
        val handle = SavedStateHandle(mapOf("novelId" to 9L, "reviewId" to id))
        val model = ReviewsViewModel(handle, ReviewRepository(api), ReviewSharing(outbox), null)
        screen.provide(ReviewsViewModel::class.java, model)

        return model
    }

    private fun button(@StringRes label: Int) = screen.compose.onNodeWithText(screen.compose.activity.getString(label))
}
