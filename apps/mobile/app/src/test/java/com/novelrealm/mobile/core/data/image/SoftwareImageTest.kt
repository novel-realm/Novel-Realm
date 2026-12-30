package com.novelrealm.mobile.core.data.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.decode.BitmapFactoryDecoder
import coil3.size.Precision
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SoftwareImageTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun decodeFromAStream() {
        val loader = ImageLoader.Builder(context).components { add(BitmapFactoryDecoder.Factory()) }.build()

        SingletonImageLoader.setUnsafe(loader)
    }

    @After
    fun restoreTheImageLoader() = SingletonImageLoader.reset()

    @Test
    fun fitsTheLongEdgeAfterReadingTheRotationAndUsesFullColor() = runTest {
        val file = folder.newFile("rotated.jpg")
        jpeg(file, Color.RED)

        val exif = ExifInterface(file.path)
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
        exif.saveAttributes()

        val bitmap = context.softwareImage(file.toUri(), 120, Precision.EXACT)

        assertNotNull(bitmap)
        assertEquals(60, bitmap?.width)
        assertEquals(120, bitmap?.height)
        assertEquals(Bitmap.Config.ARGB_8888, bitmap?.config)
    }

    @Test
    fun readsTheNewContentsOfTheSameUriAndToleratesADeletedFile() = runTest {
        val file = folder.newFile("picker.jpg")
        val uri = file.toUri()

        jpeg(file, Color.RED)

        val first = requireNotNull(context.softwareImage(uri, 120, Precision.EXACT))

        jpeg(file, Color.BLUE)

        val next = requireNotNull(context.softwareImage(uri, 120, Precision.EXACT))

        assertTrue(Color.red(first.getPixel(10, 10)) > 240)
        assertTrue(Color.blue(next.getPixel(10, 10)) > 240)

        file.delete()

        assertNull(context.softwareImage(uri, 120, Precision.EXACT))
    }

    private fun jpeg(file: File, color: Int) {
        val bitmap = createBitmap(480, 240)
        bitmap.eraseColor(color)

        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmap.recycle()
    }
}
