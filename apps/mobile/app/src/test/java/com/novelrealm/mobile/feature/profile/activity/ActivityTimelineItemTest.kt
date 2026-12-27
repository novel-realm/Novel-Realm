package com.novelrealm.mobile.feature.profile.activity

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.novelrealm.client.model.PostMediaResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.feature.profile.paging.ProfilePage
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ActivityTimelineItemTest {
    @get:Rule val screen = ScreenshotRule()
    private val compose get() = screen.compose
    private val marked = socialPost(7, text = "The ending").copy(spoiler = true)
    private val current = mutableStateOf(marked)
    private var requests = 0
    private var image: Int? = null
    private val pages = mutableListOf<Boolean>()

    @Test
    fun anOpenPostWithAMarkWaitsForOneLocalTapAndOnlyOpensThatPost() {
        show()
        compose.onNodeWithText("The ending").assertDoesNotExist()

        reveal()

        compose.onNodeWithText("The ending").assertIsDisplayed()
        assertEquals(0, requests)
        current.value = marked.copy(id = 8)
        compose.onNodeWithText("The ending").assertDoesNotExist()
    }

    @Test
    fun scrollingBackToAMarkedPostAfterAnEditRequiresAnotherTap() {
        val others = (10L..45L).map { socialPost(it, text = "Post $it") }
        screen.show {
            val page = ProfilePage(listOf(current.value) + others, loading = false)
            ProfileActivityTab(ProfileActivityUiState(page), {}, PaddingValues())
        }

        reveal()
        compose.onNodeWithText("The ending").assertIsDisplayed()

        val timeline = compose.onNode(hasScrollToIndexAction()).performScrollToIndex(30)
        compose.onNodeWithText("The ending").assertDoesNotExist()

        current.value = marked.copy(reactionCount = 1)
        timeline.performScrollToIndex(0)
        compose.onNodeWithText("The ending").assertIsDisplayed()

        timeline.performScrollToIndex(30)
        current.value = marked.copy(updatedAt = "2026-12-06T14:00:00Z", edited = true,
            content = marked.content?.copy(text = "New ending"))
        timeline.performScrollToIndex(0)

        compose.onNodeWithText("New ending").assertDoesNotExist()
        reveal()
        compose.onNodeWithText("New ending").assertIsDisplayed()
    }

    @Test
    fun oneTapAlsoLiftsTheMarkOnceTheServerReturnsTheWords() {
        current.value = marked.copy(spoilerHidden = true, content = null)
        show()

        reveal()

        assertEquals(1, requests)
        compose.onNodeWithText("The ending").assertDoesNotExist()
        current.value = marked
        compose.onNodeWithText("The ending").assertIsDisplayed()
    }

    @Test
    fun theAuthorAndUnmarkedPostsKeepTheirWordsVisible() {
        current.value = marked.copy(mine = true)
        show()
        compose.onNodeWithText("The ending").assertIsDisplayed()

        current.value = socialPost(9, text = "Ordinary words")
        compose.onNodeWithText("Ordinary words").assertIsDisplayed()
    }

    @Test
    fun aVeiledPhotoOnlyPostOpensTheSelectedImageAfterReveal() {
        val media = listOf("Left", "Right").map {
            PostMediaResponse(alt = it, colour = 0, height = 300, width = 400, url = "/photos/$it")
        }

        current.value = marked.copy(content = checkNotNull(marked.content).copy(text = null, media = media))
        show()
        compose.onNodeWithContentDescription("Right").assertDoesNotExist()
        reveal()
        compose.onNodeWithContentDescription("Right", useUnmergedTree = true).assertIsDisplayed().performClick()
        assertEquals(1, image)
    }

    @Test
    fun theEditedLabelIsAddedBesideTheExistingActivityTime() {
        current.value = marked.copy(mine = true)
        show()

        val edited = compose.activity.getString(R.string.ui_comment_edited_label)
        compose.onNodeWithText(edited, substring = true).assertDoesNotExist()

        current.value = current.value.copy(edited = true)
        compose.onNodeWithText(edited, substring = true).assertIsDisplayed()
    }

    @Test
    fun aModeratedPostTellsTheAuthorWhyOthersCannotSeeIt() {
        current.value = marked.copy(mine = true, takenDown = true)
        show()

        val message = compose.activity.getString(R.string.feed_post_moderated_message)
        compose.onNodeWithText(message).assertIsDisplayed()
        current.value = marked.copy(mine = true)
        compose.onNodeWithText(message).assertDoesNotExist()
    }

    @Test
    fun aPostRevealedHereOpensItsPageRevealed() {
        show()
        compose.onNodeWithText(compose.activity.getString(R.string.profile_activity_publication_label),
            substring = true).performClick()
        reveal()
        compose.onNodeWithText("The ending").performClick()

        assertEquals(listOf(false, true), pages)
    }

    @Test
    fun aMarkedPostTheServerOpenedForTheMemberNeedsNoOtherTap() {
        show(opened = true)
        compose.onNodeWithText("The ending").assertIsDisplayed().performClick()

        assertEquals(listOf(true), pages)
    }

    private fun show(opened: Boolean = false) {
        val place = TimelinePlace(RailSpan(above = false, below = false), opened)

        val events = TimelineEvents({ pages += it }, {}, { requests++ }, { image = it }, {})
        screen.show { ActivityTimelineItem(current.value, place, events) }
    }

    private fun reveal() {
        compose.onNodeWithText(compose.activity.getString(R.string.kit_spoiler_reveal_label)).performClick()
    }
}
