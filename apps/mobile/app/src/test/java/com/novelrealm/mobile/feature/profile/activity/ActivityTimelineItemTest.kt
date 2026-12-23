package com.novelrealm.mobile.feature.profile.activity

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.novelrealm.client.model.PostMediaResponse
import androidx.compose.ui.test.performClick
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.publication.socialPost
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
    private var opened: Int? = null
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
        assertEquals(1, opened)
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

    private fun show() {
        val place = TimelinePlace(RailSpan(above = false, below = false))

        val events = TimelineEvents({ pages += it }, {}, { requests++ }, { opened = it })
        screen.show { ActivityTimelineItem(current.value, place, events) }
    }

    private fun reveal() {
        compose.onNodeWithText(compose.activity.getString(R.string.kit_spoiler_reveal_label)).performClick()
    }
}
