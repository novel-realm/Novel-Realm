package com.novelrealm.mobile.core.ui.bookcard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.request.SuccessResult
import coil3.toBitmap
import com.novelrealm.mobile.core.ui.image.DuplicateImageInterceptor
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class BookBackdropTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun simultaneousRowsAndAReturningRowReuseOneBlurredThumbnail() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val loader = ImageLoader.Builder(context).components { add(DuplicateImageInterceptor()) }.build()
        val cover = folder.newFile("cover.png")
        val picture = createBitmap(512, 768)
        picture.eraseColor(Color.WHITE)
        Canvas(picture).drawRect(0f, 0f, 256f, 768f, Paint())
        cover.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val request = backdropRequest(context, cover, dark = false)
        val rows = List(10) { async { loader.execute(request) as SuccessResult } }.awaitAll()
        val again = loader.execute(request) as SuccessResult
        val bitmap = again.image.toBitmap()

        assertEquals(1, rows.count { it.dataSource != DataSource.MEMORY_CACHE })
        assertEquals(DataSource.MEMORY_CACHE, again.dataSource)
        assertSame(rows.first().image, again.image)
        assertTrue(bitmap.width < bitmap.height && bitmap.height <= 128)
        assertTrue(Color.red(bitmap.getPixel(bitmap.width / 2, 0)) in 1..254)
        loader.shutdown()
    }

    @Test
    fun anAlmostWhiteCoverIsSoftenedForTheDarkThemeAloneEvenWhenTheOtherOneIsStillInMemory() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val loader = ImageLoader.Builder(context).build()
        val cover = folder.newFile("white.png")
        cover.outputStream().use { file ->
            createBitmap(64, 96).apply { eraseColor(Color.WHITE) }.compress(Bitmap.CompressFormat.PNG, 100, file)
        }

        val shades = listOf(false, true, false).map { dark ->
            val drawn = loader.execute(backdropRequest(context, cover, dark)) as SuccessResult

            Color.red(drawn.image.toBitmap().getPixel(0, 0))
        }

        assertEquals(listOf(255, 168, 255), shades)
        loader.shutdown()
    }
}
