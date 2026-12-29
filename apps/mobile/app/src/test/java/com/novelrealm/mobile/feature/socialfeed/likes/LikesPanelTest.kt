package com.novelrealm.mobile.feature.socialfeed.likes

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.likes.FakeLikeApi
import com.novelrealm.mobile.core.data.likes.LikesRepository
import com.novelrealm.mobile.core.data.likes.LikesTarget
import com.novelrealm.mobile.core.data.likes.liker
import com.novelrealm.mobile.core.database.write.KeyedLocks
import com.novelrealm.mobile.core.designsystem.sheetmotion.rememberSheetExit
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

private const val POLL_MILLIS = 31_000L

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class LikesPanelTest {
    @get:Rule val screen = ScreenshotRule()
    private val server = FakeLikeApi(listOf(liker(2, "Kaito"), liker(5, "Nox")))
    private val steps = mutableListOf<String>()

    @Test
    fun aMemberOpensInThePlaceOfTheList() {
        show()
        assertTitled(2)
        screen.compose.onNodeWithText("Kaito").performClick()

        assertEquals(listOf("closed", "member 2"), steps)
    }

    @Test
    fun aHeartTakenBackLeavesTheOpenList() {
        show()
        screen.compose.onNodeWithText("Nox").assertIsDisplayed()

        server.likers = server.likers.dropLast(1)
        screen.compose.mainClock.advanceTimeBy(POLL_MILLIS)

        screen.compose.onNodeWithText("Nox").assertDoesNotExist()
        screen.compose.onNodeWithText("Kaito").assertIsDisplayed()
        assertTitled(1)
    }

    @Test
    fun theListClosesWhenItsPostIsRemoved() {
        show()
        server.removed = true
        screen.compose.mainClock.advanceTimeBy(POLL_MILLIS)
        screen.compose.waitForIdle()

        assertEquals(listOf("closed"), steps)
    }

    private fun show() {
        val heart = PressedHeart(LikesTarget.Post(7), count = 2, revealed = false)
        val model = LikesViewModel(heart.savedIn(SavedStateHandle()), LikesRepository(server, KeyedLocks()))

        screen.show { LikesPanel(heart, { steps += "member $it" }, rememberSheetExit { steps += "closed" }, model) }
    }

    private fun assertTitled(count: Int) {
        val title = screen.compose.activity.getString(R.string.feed_likes_title, count)
        screen.compose.onNodeWithText(title).assertIsDisplayed()
    }
}
