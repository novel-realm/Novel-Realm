package com.novelrealm.mobile.core.ui.card.picture

import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class CardPictureTest {
    @get:Rule val compose = createComposeRule()

    @After
    fun restoreTheImageLoader() = SingletonImageLoader.reset()

    @Test
    fun thePrintReplacesThePlaceholderWithoutPaintingOverIt() {
        val ready = CompletableDeferred<Unit>()
        val card = CardFace("Words", "Dracula", null, null, CardImage("print", null, 64, 64))
        var placeholder = Color.Unspecified

        loadAfter(ready)
        compose.setContent {
            NovelRealmTheme {
                placeholder = materialColors().surfaceSubtle
                CardPicture(card, Modifier.size(64.dp).background(Color.Magenta).testTag("print"))
            }
        }

        assertEquals(placeholder, pixel(1))
        ready.complete(Unit)
        compose.waitUntil(5_000L) { pixel(1) == Color.Green }

        assertEquals(Color.Magenta, pixel(3))
    }

    private fun pixel(quarter: Int): Color {
        val pixels = compose.onNodeWithTag("print").captureToImage().toPixelMap()

        return pixels[pixels.width * quarter / 4, pixels.height / 2]
    }

    private fun loadAfter(ready: CompletableDeferred<Unit>) {
        // Leave one half transparent to expose any fill still being drawn beneath the loaded picture.
        val image = createBitmap(64, 64)
        Canvas(image).drawRect(0f, 0f, 32f, 64f, Paint().apply { color = Color.Green.toArgb() })

        val print = Interceptor { chain ->
            ready.await()
            SuccessResult(image.asImage(), chain.request, DataSource.MEMORY)
        }

        SingletonImageLoader.setUnsafe(ImageLoader.Builder(RuntimeEnvironment.getApplication())
            .components { add(print) }.build())
    }
}
