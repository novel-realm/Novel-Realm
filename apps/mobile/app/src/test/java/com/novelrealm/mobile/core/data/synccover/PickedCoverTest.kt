package com.novelrealm.mobile.core.data.synccover

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import coil3.serviceLoaderEnabled
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.io.File
import java.util.Base64
import kotlin.random.Random
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Images of 2 by 3 pixels. */
private val JPEG = decoded(
    "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAFA3PEY8MlBGQUZaVVBfeMiCeG5uePWvuZHI////////////////////////////////" +
    "////////////////////wAALCAADAAIBAREA/8QAFAABAAAAAAAAAAAAAAAAAAAAA//EABQQAQAAAAAAAAAAAAAAAAAAAAD/2gAI" +
    "AQEAAD8AN//Z",
)

private val PNG = decoded(
    "iVBORw0KGgoAAAANSUhEUgAAAAIAAAADAQAAAACRkeMsAAAADklEQVR42mM4wMTAxAAAA9IAxaASFpYAAAAASUVORK5CYII=",
)

private val WEBP = decoded("UklGRh4AAABXRUJQVlA4TBEAAAAvAYAAAAdQlCIXpf+BiOh/AAA=")

/** Images of one colour: the first has the 50 million pixels the server decodes at most, the second one row more. */
private val LARGEST = decoded("UklGRh4AAABXRUJQVlA4TBEAAAAvP18aBgdQlCIXpf+BiOh/AAA=")
private val OVERSIZED = decoded("UklGRh4AAABXRUJQVlA4TBEAAAAvP58aBgdQlCIXpf+BiOh/AAA=")

private const val SIDE = 1920

private fun decoded(image: String): ByteArray = Base64.getDecoder().decode(image)

/** The image a member picks goes to the sync as it is when the server keeps it so. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class PickedCoverTest {

    private val io = UnconfinedTestDispatcher()

    @get:Rule
    val folder = TemporaryFolder()

    private val context = RuntimeEnvironment.getApplication()

    private val picked = PickedCover(context, CardMediaRepository(context, io), io)

    /** What the image loader reads in the picked image; it reads the file itself without one. */
    private var loaded: Bitmap? = null

    @Before
    fun useAnImageLoaderThatReadsFiles() {
        val loading = Interceptor { chain ->
            loaded?.let { SuccessResult(it.asImage(), chain.request, DataSource.DISK) } ?: chain.proceed()
        }

        SingletonImageLoader.setUnsafe(ImageLoader.Builder(context)
            .serviceLoaderEnabled(false)
            .components { add(loading) }
            .build())
    }

    @After
    fun restoreTheImageLoader() = SingletonImageLoader.reset()

    @Test
    fun anImageTheServerKeepsIsTakenAsItIsSoThatItHashesTheSameEverywhere() = runTest {
        listOf(JPEG, PNG, WEBP, LARGEST).forEach { assertArrayEquals(it, picked.bytes(file(it))) }
    }

    @Test
    fun anImageOfMorePixelsThanTheServerDecodesBecomesAJpeg() = runTest {
        loaded = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)

        assertEquals("image/jpeg", CustomCovers.typeOf(checkNotNull(picked.bytes(file(OVERSIZED)))))
    }

    @Test
    fun aJpegOfAVeryDetailedImageStaysWithinWhatTheServerKeeps() = runTest {
        val random = Random(1)
        val noise = IntArray(SIDE * SIDE) { Color.BLACK or random.nextInt() }
        loaded = Bitmap.createBitmap(noise, SIDE, SIDE, Bitmap.Config.ARGB_8888)

        assertTrue(CustomCovers.isSyncable(checkNotNull(picked.bytes(file("GIF89a".toByteArray())))))
    }

    @Test
    fun aFileThatOnlyBeginsAsAnImageOrIsNoneIsNoCover() = runTest {
        val unreadable = listOf(JPEG.copyOf(4), PNG.copyOf(8), WEBP.copyOf(16), "not an image".toByteArray())

        unreadable.forEach { assertNull(picked.bytes(file(it))) }
    }

    @Test
    fun anImageThatCannotBeReadIsNone() = runTest {
        assertNull(picked.bytes(Uri.fromFile(File(folder.root, "missing.jpg"))))
    }

    private fun file(bytes: ByteArray): Uri = Uri.fromFile(folder.newFile().apply { writeBytes(bytes) })
}
