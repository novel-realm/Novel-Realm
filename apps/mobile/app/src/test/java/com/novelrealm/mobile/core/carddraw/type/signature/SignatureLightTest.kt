package com.novelrealm.mobile.core.carddraw.type.signature

import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.createBitmap
import com.novelrealm.mobile.core.carddraw.composition.light.CREAM
import com.novelrealm.mobile.core.carddraw.decor.SealRed
import com.novelrealm.mobile.core.carddraw.picture.font.ForgeFonts
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.carddraw.press.CardPart
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.press.CardSubject
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardSignature
import com.novelrealm.mobile.core.designsystem.tonal.luminanceOf
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val WIDTH = 1080
private const val HEIGHT = 1350

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SignatureLightTest {
    private val fonts by lazy { ForgeFonts(RuntimeEnvironment.getApplication().assets) }

    @Test
    fun aSignatureIsDarkOnPaperAndLightOnTheDarkPictureItIsDraggedTo() {
        for (decor in listOf(CardDecor.NONE, CardDecor.GLASS)) {
            assertTrue("$decor at home", light(decor, CardMoves()) < .1)
            assertTrue("$decor on the picture", light(decor, CardMoves(creditY = -2000)) > .7)
        }
    }

    @Test
    fun aSignatureLeftOnPaperStaysDarkWhenTheWordsGoOntoThePicture() {
        assertTrue(light(CardDecor.NONE, CardMoves(textY = -2000)) < .1)
    }

    @Test
    fun aSealShowsItsLettersInCreamWhereItsRedIsLost() {
        val seal = CardLook(signature = CardSignature.SEAL)

        assertTrue(cream(seal.copy(tint = CardColor.KEY)) > 0)
        assertEquals(0, cream(seal.copy(tint = CardColor.PAPER)))
    }

    private fun cream(look: CardLook): Int =
        signature(CardRecipe(look)).withIndex().count { it.index % WIDTH > WIDTH / 2 && it.value == CREAM }

    private fun light(decor: CardDecor, moves: CardMoves): Double {
        val look = CardLook(
            ground = CardGround.ETCHING, tint = CardColor.PAPER, decor = decor, place = CardPlace.BOTTOM,
        )

        return signature(CardRecipe(look, moved = moves))
            .filter { Color.alpha(it) == 255 }.map { luminanceOf(it) }.average()
    }

    private fun signature(recipe: CardRecipe): IntArray {
        val night = createBitmap(200, 300).apply { eraseColor(Color.BLACK) }
        val palette = CardPalette(
            SealRed, Color.CYAN, Color.BLACK, Color.GRAY, Color.WHITE, Color.WHITE, Color.BLACK,
        )

        val subject = CardSubject("A short line.", "Lost Novel", "Chapter 2")
        val sheet = CardPress.compose(recipe, subject, CardPictures(night, palette, fonts))
        val target = createBitmap(WIDTH, HEIGHT)
        val pixels = IntArray(WIDTH * HEIGHT)

        sheet.draw(Canvas(target), CardPart.SIGNATURE)
        target.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)

        return pixels
    }
}
