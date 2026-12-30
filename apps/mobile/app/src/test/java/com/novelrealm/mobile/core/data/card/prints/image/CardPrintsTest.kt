package com.novelrealm.mobile.core.data.card.prints.image

import android.graphics.Bitmap
import android.net.Uri
import androidx.core.graphics.createBitmap
import coil3.ImageLoader
import coil3.SingletonImageLoader
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.delivery.PrintDelivery
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.data.card.prints.media.CardPhotos
import com.novelrealm.mobile.core.data.card.prints.media.CardRenderer
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.CardFiles
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class CardPrintsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val worker = UnconfinedTestDispatcher()
    private val saved = CardPrint(local = "saved")
    private val document by lazy { File(folder.root, "card.png") }

    private val prints by lazy {
        val disk = CardDisk(CardFiles(folder.newFolder(), folder.newFolder()), 1, worker, { "Style $it" }) { true }
        val media = CardMediaRepository(RuntimeEnvironment.getApplication(), worker)
        val photos = CardPhotos(disk, media)

        disk.files.image("saved").apply { parentFile?.mkdirs() }.outputStream()
            .use { createBitmap(4, 5).compress(Bitmap.CompressFormat.PNG, 100, it) }

        CardPrints(disk, media, photos, CardRenderer(disk, media, photos) { null },
            PrintDelivery(disk, { _, _, _ -> error("Nothing is sent here") }) {})
    }

    @Before
    fun readTheRealFiles() = SingletonImageLoader.setUnsafe(ImageLoader(RuntimeEnvironment.getApplication()))

    @After
    fun restoreTheImageLoader() = SingletonImageLoader.reset()

    @Test
    fun aPictureThatIsNowhereToBeReadIsNotBlamedOnTheRoomLeft() {
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message), download(CardPrint(), document))
    }

    @Test
    fun aPictureThatCannotBeWrittenAsksForRoom() {
        val nowhere = File(folder.root, "missing/card.png")

        assertEquals(UiText.Resource(R.string.ui_image_download_failed_message), download(saved, nowhere))
    }

    @Test
    fun aSavedPictureHasNothingToSay() {
        assertNull(download(saved, document))
        assertTrue(document.length() > 0)
    }

    @Test
    fun aSavedPortraitOpensAtPreviewSizeAndStillLeavesAtItsFullSize() = runBlocking {
        val source = requireNotNull(prints.picture(saved) as? File)
        source.outputStream().use { createBitmap(1080, 1350).compress(Bitmap.CompressFormat.JPEG, 90, it) }

        val preview = requireNotNull(prints.bitmap(saved, previewWidth = 540))
        val full = requireNotNull(prints.bitmap(saved))

        assertEquals(540, preview.width)
        assertEquals(675, preview.height)
        assertEquals(1080, full.width)
        assertEquals(1350, full.height)
    }

    private fun download(print: CardPrint, file: File) = runBlocking { prints.download(print, Uri.fromFile(file)) }
}
