package com.novelrealm.mobile.core.carddraw.decor

import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.core.carddraw.picture.font.ForgeFonts
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.carddraw.press.CardPart
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.press.CardSubject
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardSignature
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MonogramSealTest {
    @Test
    fun theStampTravelsWithTheSignatureAndKeepsItsLetterCutouts() {
        val fonts = ForgeFonts(InstrumentationRegistry.getInstrumentation().targetContext.assets)
        val palette = CardPalette(Color.RED, Color.BLUE, Color.BLACK, Color.GRAY, Color.WHITE, Color.WHITE, Color.BLACK)
        val subject = CardSubject("The wind fell.", "Lord of the Mysteries", "Chapter 1")
        val recipe = CardRecipe(CardStyle.ANNOTATED.look.copy(signature = CardSignature.SEAL))
        val sheet = CardPress.compose(recipe, subject, CardPictures(null, palette, fonts))
        val target = createBitmap(1080, 1350)

        sheet.draw(Canvas(target), CardPart.SIGNATURE)

        val pixels = IntArray(80 * 80)
        target.getPixels(pixels, 0, 80, 895, 1159, 80, 80)

        assertTrue(pixels.any { Color.red(it) > Color.green(it) && Color.alpha(it) == 255 })
        assertTrue(pixels.any { it == Color.TRANSPARENT })
        assertEquals(Color.TRANSPARENT, target.getPixel(0, 0))

        sheet.draw(Canvas(target))
        target.getPixels(pixels, 0, 80, 895, 1159, 80, 80)

        assertTrue(pixels.all { Color.alpha(it) == 255 })
        target.recycle()
    }
}
