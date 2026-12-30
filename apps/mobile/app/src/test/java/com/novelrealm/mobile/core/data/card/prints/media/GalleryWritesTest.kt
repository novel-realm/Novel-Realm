package com.novelrealm.mobile.core.data.card.prints.media

import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.core.graphics.createBitmap
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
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
class GalleryWritesTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun galleryDocumentAndShareHaveTheSamePixelsWhileThePrintTravelsAsJpeg() {
        val bitmap = createBitmap(32, 48).apply { eraseColor(Color.BLUE) }
        val document = temp.newFile("download.png")
        val jpeg = temp.newFile("print.jpg")
        val resolver = RuntimeEnvironment.getApplication().contentResolver

        resolver.writeImage(bitmap, Uri.fromFile(document))

        val shared = shareFile(temp.root, bitmap, 2)
        jpeg.outputStream().use(bitmap::writeJpeg)

        assertEquals(Color.BLUE, BitmapFactory.decodeFile(document.path).getPixel(0, 0))
        assertEquals(Color.BLUE, BitmapFactory.decodeFile(shared.path).getPixel(0, 0))

        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(jpeg.path, size)

        assertEquals("image/jpeg", size.outMimeType)
        assertEquals(32, size.outWidth)
        assertEquals(48, size.outHeight)
    }

    @Test
    fun anUnwritableShareFolderLeavesNoPartialImage() {
        val missing = File(temp.root, "missing")

        assertThrows(IOException::class.java) { shareFile(missing, createBitmap(3, 4), null) }

        assertFalse(missing.exists())
    }
}
