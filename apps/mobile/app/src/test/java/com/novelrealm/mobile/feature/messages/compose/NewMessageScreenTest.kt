package com.novelrealm.mobile.feature.messages.compose

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messages.MessagePagingFixture
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import java.io.IOException
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class NewMessageScreenTest {
    @get:Rule val screen = ScreenshotRule()
    private val compose get() = screen.compose

    @Test
    fun aFailedSearchKeepsItsFieldForTheNextOne() {
        val pages = MessagePagingFixture()
        val field = compose.activity.getString(R.string.messages_compose_recipient_label)
        pages.beforeFirst = { throw IOException("offline") }
        screen.provide(NewMessageViewModel::class.java, NewMessageViewModel(pages.directory, pages.conversations))
        screen.show { NewMessageScreen(NewMessageNavigation({}, { _, _ -> })) }

        compose.onNodeWithText(compose.activity.getString(R.string.common_retry)).assertIsDisplayed()
        compose.onNodeWithContentDescription(field).assertIsDisplayed()

        pages.beforeFirst = {}
        compose.onNodeWithContentDescription(field).performTextInput("Ken")

        compose.waitUntil { compose.onAllNodesWithText("Kenji").fetchSemanticsNodes().isNotEmpty() }
    }
}
