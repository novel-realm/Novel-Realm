package com.novelrealm.mobile.core.ui.comment.reaction

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.novelrealm.client.model.ReactorResponse
import com.novelrealm.mobile.R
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ReactorsSheetRowsTest {
    @get:Rule val screen = ScreenshotRule()
    private val compose get() = screen.compose
    private val opened = mutableListOf<Long>()
    private var retries = 0
    private val kaito = ReactorResponse(avatarUrl = null, emoji = "🔥", mine = false, pseudo = "Kaito", userId = 2)
    private val mira = kaito.copy(emoji = "😂", mine = true, pseudo = "Mira", userId = 1)

    private fun show(details: ReactorsDetails, canOpen: (Long) -> Boolean = { true }) = screen.show {
        ReactorsSheet(details, ReactorsSheetActions(opened::add, { retries++ }, rememberSheetExit {}, canOpen))
    }

    @Test
    fun theEmojiStandsBesideTheMemberOnlyAmongEveryReaction() {
        show(ReactorsDetails(listOf(kaito, mira)))

        val reaction = hasText("Kaito") and hasText(kaito.emoji)
        compose.onNode(reaction).assertIsDisplayed()

        compose.onNode(hasText(kaito.emoji) and !hasText("Kaito")).performClick()

        compose.onNodeWithText("Kaito").assertIsDisplayed()
        compose.onNode(reaction).assertDoesNotExist()
        compose.onNodeWithText("Mira").assertDoesNotExist()
    }

    @Test
    fun onlyAMemberTheReaderMayVisitOpens() {
        show(ReactorsDetails(listOf(kaito, mira))) { it != kaito.userId }

        compose.onNodeWithText("Kaito").performClick()
        compose.onNodeWithText("Mira").performClick()

        assertEquals(listOf(mira.userId), opened)
    }

    @Test
    fun reactionsThatCouldNotBeReadAreAskedAgain() {
        show(ReactorsDetails(failed = true))
        compose.onNodeWithText(compose.activity.getString(R.string.ui_reactions_load_error_message)).assertIsDisplayed()

        compose.onNodeWithText(compose.activity.getString(R.string.common_retry)).performClick()

        assertEquals(1, retries)
    }
}
