package com.novelrealm.mobile.core.ui.gif

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toDrawable
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import java.io.IOException
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val GIF = "gif"
private const val END = "end"

/** A GIF whose files could not load, on a page the member scrolls once the network is back. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class GifImageReloadTest {
    @get:Rule val screen = ScreenshotRule()
    private val compose get() = screen.compose
    private var offline = true

    @Before
    fun loadFromTheNetworkOfTheTest() {
        val network = Interceptor { chain ->
            if (offline) throw IOException("offline")

            SuccessResult(0.toDrawable().asImage(), chain.request, DataSource.NETWORK)
        }

        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(RuntimeEnvironment.getApplication()).components { add(network) }.build())
    }

    @After
    fun forgetTheLoader() = SingletonImageLoader.reset()

    @Test
    fun aGifThatLoadsOnItsReturnToTheScreenIsNoLongerShownBroken() {
        val broken = compose.activity.getString(R.string.ui_image_unavailable_description)
        screen.show {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Box(Modifier.size(200.dp).testTag(GIF)) {
                    AnimatedGif(GifSource("moving", "still", NrMotion.Full))
                }

                Spacer(Modifier.height(2_000.dp))
                Box(Modifier.size(1.dp).testTag(END))
            }
        }

        compose.onNodeWithContentDescription(broken).assertIsDisplayed()

        offline = false
        compose.onNodeWithTag(END).performScrollTo()
        compose.onNodeWithTag(GIF).performScrollTo()

        compose.onNodeWithContentDescription(broken).assertDoesNotExist()
    }
}
