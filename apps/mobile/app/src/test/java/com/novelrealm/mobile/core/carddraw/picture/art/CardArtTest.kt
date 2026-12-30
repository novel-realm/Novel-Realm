package com.novelrealm.mobile.core.carddraw.picture.art

import android.graphics.Color
import androidx.core.graphics.createBitmap
import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CardArtTest {
    private val passage = CardPassage("Words", 18L, "Book", null, 1, "Chapter")
    private val art = CardArt(RuntimeEnvironment.getApplication().assets)

    @Test
    fun usesTheSamePaintingAndColorsWhenTheBookIsTranslatedOrAnAssetRetires() {
        val initial = art.pictures(CardPicture(), passage, null, null)
        val retired = CardPicture(PictureSource.PAINTING, "unknown")
        val reopened = art.pictures(retired, passage.copy(novel = "Livre"), null, null)

        assertEquals(1350, initial.bitmap?.height)
        assertEquals(Painting.NORTH_CAPE.palette, initial.novel)
        assertEquals(initial.palette, reopened.palette)
        assertEquals(initial.novel, reopened.novel)
        assertEquals(CardPlace.MIDDLE, reopened.place)
    }

    @Test
    fun aPhotoKeepsItsWholeImageAndTheNovelKeepsItsOwnColors() {
        val cover = createBitmap(36, 48).apply { eraseColor(Color.RED) }
        val photo = createBitmap(36, 48).apply { eraseColor(Color.BLUE) }
        val picture = CardPicture(PictureSource.PHOTO)

        val result = art.pictures(picture, passage, cover, photo)

        assertSame(photo, result.bitmap)
        assertEquals(CardBox(0f, 0f, 1f, 1f), result.bare)
        assertEquals(art.cover(cover).palette, result.novel)
        assertEquals(art.cover(photo).palette, result.palette)
        assertNotEquals(result.novel, result.palette)
    }

    @Test
    fun usesTheChosenPaintingEvenWhenTheCoverIsPresent() {
        val cover = createBitmap(36, 48).apply { eraseColor(Color.RED) }
        val picture = CardPicture(PictureSource.PAINTING, Painting.VESUVIUS.id)

        val result = art.pictures(picture, passage, cover, null)

        assertEquals(Painting.VESUVIUS.palette, result.palette)
        assertEquals(CardPlace.BOTTOM, result.place)
        assertEquals(art.cover(cover).palette, result.novel)
    }
}
