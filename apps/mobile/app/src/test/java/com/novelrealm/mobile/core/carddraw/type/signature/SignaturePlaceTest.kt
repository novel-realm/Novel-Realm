package com.novelrealm.mobile.core.carddraw.type.signature

import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.createBitmap
import com.novelrealm.mobile.core.carddraw.picture.font.ForgeFonts
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.carddraw.press.CardPart
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.press.CardSubject
import com.novelrealm.mobile.core.data.card.recipe.CardFrame
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardSignature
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

private const val WIDTH = 540
private const val HEIGHT = 675
private const val VIVID = 140
private const val MAT = 22

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SignaturePlaceTest {
    private val palette = CardPalette(
        Color.BLUE, Color.CYAN, Color.BLACK, Color.GRAY, Color.WHITE, Color.WHITE, Color.BLACK,
    )

    @Test
    fun theSealKeepsItsRedOnTheDarkPictureOfALightCard() {
        for (ground in listOf(CardGround.HALF, CardGround.BOOK)) {
            assertTrue("$ground", redInTheCorner(ground) > 400)
        }
    }

    @Test
    fun aSignatureDraggedToAnEdgeStopsAtTheMat() {
        for (signature in listOf(CardSignature.LEFT, CardSignature.ENDS)) {
            for (ground in listOf(CardGround.PLAIN, CardGround.COVER)) {
                val look = CardLook(ground = ground, frame = CardFrame.MOUNT, signature = signature)

                assertEquals("$signature on $ground", 0, inkOnTheMat(look, CardMoves(creditX = -2000, creditY = 2000)))
                assertEquals("$signature on $ground", 0, inkOnTheMat(look, CardMoves(creditX = 2000, creditY = 2000)))
            }
        }
    }

    private fun inkOnTheMat(look: CardLook, moves: CardMoves): Int {
        val pictures = CardPictures(null, palette, ForgeFonts(RuntimeEnvironment.getApplication().assets))
        val recipe = CardRecipe(look, moved = moves)
        val sheet = CardPress.compose(recipe, CardSubject("A short line.", "Lost Novel", "Chapter 2"), pictures)
        val target = createBitmap(WIDTH, HEIGHT)
        val pixels = IntArray(WIDTH * HEIGHT)

        sheet.draw(Canvas(target), CardPart.SIGNATURE)
        target.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)

        assertTrue(pixels.any { Color.alpha(it) > VIVID })

        return pixels.indices.count { index ->
            val x = index % WIDTH
            val y = index / WIDTH
            val mat = minOf(x, y, WIDTH - 1 - x, HEIGHT - 1 - y) < MAT

            mat && Color.alpha(pixels[index]) > VIVID
        }
    }

    private fun redInTheCorner(ground: CardGround): Int {
        val night = createBitmap(200, 300).apply { eraseColor(Color.BLACK) }
        val pictures = CardPictures(night, palette, ForgeFonts(RuntimeEnvironment.getApplication().assets))
        val recipe = CardRecipe(CardLook(ground = ground, signature = CardSignature.SEAL))
        val sheet = CardPress.compose(recipe, CardSubject("A short line.", "Lost Novel", "Chapter 2"), pictures)
        val target = createBitmap(WIDTH, HEIGHT)
        val pixels = IntArray(WIDTH * HEIGHT)

        sheet.draw(Canvas(target))
        target.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)

        return pixels.count { Color.red(it) > VIVID && Color.green(it) < VIVID / 2 }
    }
}
