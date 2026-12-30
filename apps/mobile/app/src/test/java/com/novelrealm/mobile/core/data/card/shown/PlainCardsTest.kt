package com.novelrealm.mobile.core.data.card.shown

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.decode.BitmapFactoryDecoder
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.ui.card.picture.CardFace
import com.novelrealm.mobile.core.ui.card.picture.PlainCard
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import kotlinx.coroutines.test.StandardTestDispatcher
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
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlainCardsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val worker = StandardTestDispatcher()
    private val context = RuntimeEnvironment.getApplication()
    private val media = CardMediaRepository(context, worker)
    private val cards = PlainCards(media, worker)
    private val quote = CardFace("The sea withdrew.", "Tides", 9.0, null, null, novelId = 18)

    @Before
    fun readCoversFromAStream() {
        val loader = ImageLoader.Builder(context).components { add(BitmapFactoryDecoder.Factory()) }.build()

        SingletonImageLoader.setUnsafe(loader)
    }

    @After
    fun restoreTheImageLoader() = SingletonImageLoader.reset()

    @Test
    fun aQuoteWithoutACoverIsDrawnOnThePaintingOfItsNovelInTheShapeOfItsPlace() = runTest(worker) {
        val card = cards.draw(PlainCard(quote), 400)

        val square = cards.draw(PlainCard(quote, ratio = 1f), 400)

        assertEquals(400 to 500, card?.run { width to height })
        assertEquals(400 to 400, square?.run { width to height })
    }

    @Test
    fun theColoursOfTheCoverStandBehindTheWords() = runTest(worker) {
        val cover = folder.newFile("cover.png")
        cover.outputStream().use { file ->
            createBitmap(300, 450).apply { eraseColor(Color.rgb(180, 20, 20)) }
                .compress(Bitmap.CompressFormat.PNG, 100, file)
        }

        val card = cards.draw(PlainCard(quote.copy(cover = "file://${cover.path}")), 400)
        val corner = requireNotNull(card)[390, 10]

        assertTrue(Color.red(corner) > 2 * Color.blue(corner))
    }

    @Test
    fun aCoverThatCannotBeReadIsSaidRatherThanReplaced() = runTest(worker) {
        val lost = quote.copy(cover = "file://${folder.root}/lost.png")

        assertNull(cards.draw(PlainCard(lost), 400))
        assertNotNull(cards.draw(PlainCard(lost.copy(cover = null)), 400))
    }
}
