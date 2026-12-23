package com.novelrealm.mobile.feature.socialfeed.timeline

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class FeedListTest {
    @get:Rule val screen = ScreenshotRule()
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun aPostThatCouldNotLeaveShowsAboveATabThatDoesNotLoad() {
        val testbed = FeedTestbed(Dispatchers.Main, folder.root)
        val model = testbed.model { throw IOException("offline") }
        val compose = screen.compose
        val unreachable = compose.activity.getString(R.string.error_network_unreachable_message)

        val navigation = FeedNavigation({}, {}, {}, {}, {}, { _, _ -> })

        screen.show { FeedScreen(navigation, following = model, community = model) }
        compose.runOnIdle { testbed.outbox.send(PostDraft(text = "Written offline")) }

        compose.onNodeWithContentDescription(compose.activity.getString(R.string.feed_abandon_post_description))
            .assertIsDisplayed()
        compose.onNodeWithText(unreachable).assertIsDisplayed()
    }
}
