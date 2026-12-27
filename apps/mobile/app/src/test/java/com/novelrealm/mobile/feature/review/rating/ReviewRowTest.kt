package com.novelrealm.mobile.feature.review.rating

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.novelrealm.client.model.ReviewResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ReviewRowTest {
    @get:Rule val compose = createComposeRule()

    private val review = ReviewResponse(authorDeleted = false, avatarUrl = null, body = "The queen dies",
        createdAt = "2026-12-22T10:00:00Z", id = 3, postId = null, pseudo = "Reader", rating = 4,
        updatedAt = "2026-12-22T10:00:00Z", userId = 2)

    @Test
    fun aMarkedReviewStaysOpenAcrossARotationOnceRevealed() {
        val restoration = StateRestorationTester(compose)
        val application = RuntimeEnvironment.getApplication()

        restoration.setContent {
            NovelRealmTheme {
                ReviewRow(review.copy(spoiler = true), mine = false, onOpenMember = {})
            }
        }

        compose.onNodeWithText(application.getString(R.string.common_spoiler_label)).assertIsDisplayed()
        compose.onNodeWithText(application.getString(R.string.kit_spoiler_reveal_label)).performClick()
        compose.onNodeWithText("The queen dies").assertIsDisplayed()

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("The queen dies").assertIsDisplayed()
    }

    @Test
    fun restoringAnOldRevealDoesNotExposeAnEditedReview() {
        val restoration = StateRestorationTester(compose)
        val reveal = RuntimeEnvironment.getApplication().getString(R.string.kit_spoiler_reveal_label)
        var latest = review.copy(spoiler = true)

        restoration.setContent { NovelRealmTheme { ReviewRow(latest, mine = false, onOpenMember = {}) } }
        compose.onNodeWithText(reveal).performClick()
        compose.onNodeWithText("The queen dies").assertIsDisplayed()

        latest = latest.copy(body = "The king dies too", updatedAt = "2026-12-23T10:00:00Z")
        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("The king dies too").assertDoesNotExist()
        compose.onNodeWithText(reveal).assertIsDisplayed()
    }

    @Test
    fun onlyOtherReadersSeeAVeilAndOnlyForAMarkedReview() {
        val shown = mutableStateOf(review)
        val mine = mutableStateOf(false)
        compose.setContent { NovelRealmTheme { ReviewRow(shown.value, mine.value, {}) } }

        compose.onNodeWithText("The queen dies").assertIsDisplayed()

        shown.value = review.copy(spoiler = true)
        compose.onNodeWithText("The queen dies").assertDoesNotExist()

        mine.value = true
        compose.onNodeWithText("The queen dies").assertIsDisplayed()
    }

    @Test
    fun theAuthorOfAReviewLeadsToTheirProfileUnlessTheirAccountIsGone() {
        val opened = mutableListOf<Long>()
        val shown = mutableStateOf(review)

        compose.setContent { NovelRealmTheme { ReviewRow(shown.value, mine = false, { opened += it }) } }
        compose.onNodeWithText("Reader").performClick()
        compose.waitForIdle()

        shown.value = review.copy(authorDeleted = true)

        compose.onNodeWithText(RuntimeEnvironment.getApplication().getString(R.string.common_deleted_account_label))
            .assertHasNoClickAction()
        assertEquals(listOf(2L), opened)
    }
}
