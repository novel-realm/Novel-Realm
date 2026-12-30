package com.novelrealm.mobile.core.carddraw.composition.light

import android.graphics.Color
import androidx.core.graphics.createBitmap
import com.novelrealm.mobile.core.carddraw.picture.font.ForgeFonts
import com.novelrealm.mobile.core.carddraw.press.CardContrast
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.press.CardSubject
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardFrame
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.designsystem.tonal.contrastRatio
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

private const val PAPER = 0xFFE7E8D3.toInt()
private const val FOREST = 0xFF1B2E1E.toInt()

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LetterInkTest {
    @Test
    fun darkLettersStayDarkUnderAPaleHighlighter() {
        assertEquals(FOREST, inkOnDye(FOREST, PAPER, 0xFFD9DCB0.toInt()))
    }

    @Test
    fun darkLettersTurnToCreamUnderAHighlighterThatHidesThem() {
        assertEquals(CREAM, inkOnDye(FOREST, PAPER, 0xFF4E523F.toInt()))
    }

    @Test
    fun aHighlighterDarkOnlyThroughItsGroundHidesTheLettersAsWell() {
        assertEquals(CREAM, inkOnDye(FOREST, 0xFF5A6B50.toInt(), 0xFFB0A080.toInt()))
    }

    @Test
    fun aMarkerStripAndBrushSwitchToDarkLettersAtDifferentShades() {
        val middle = 0xFF808080.toInt()
        val lighter = 0xFF909090.toInt()
        val dark = 0xFF1B1714.toInt()

        assertEquals(dark, CardContrast.inkOnMarker(middle, CREAM))
        assertEquals(CREAM, CardContrast.stripInk(middle, CREAM))
        assertEquals(dark, CardContrast.stripInk(lighter))
        assertEquals(0xFFFFF9EE.toInt(), CardContrast.brushInk(lighter))
    }

    @Test
    fun wordsDraggedOntoThePictureOfALightCardFindTheirInkThere() {
        val night = createBitmap(200, 300).apply { eraseColor(Color.BLACK) }
        val palette = CardPalette(
            Color.BLUE, Color.CYAN, Color.BLACK, Color.GRAY, Color.WHITE, Color.WHITE, Color.BLACK,
        )

        val pictures = CardPictures(night, palette, ForgeFonts(RuntimeEnvironment.getApplication().assets))
        val subject = CardSubject("A short line.", "Novel", "Chapter 2")

        for (ground in listOf(CardGround.HALF, CardGround.ETCHING, CardGround.FADE)) {
            val home = CardRecipe(CardLook(ground = ground, tint = CardColor.PAPER, place = CardPlace.BOTTOM))
            val moved = home.copy(moved = CardMoves(textY = -2000))

            assertTrue("$ground", luminanceOf(CardPress.compose(home, subject, pictures).colors.ink) < .1)
            assertTrue("$ground", luminanceOf(CardPress.compose(moved, subject, pictures).colors.ink) > .7)
        }
    }

    @Test
    fun aFrameContrastsWithTheCardAndNotWithTheWindowOfItsWords() {
        val palette = CardPalette(
            Color.BLUE, Color.CYAN, Color.BLACK, Color.GRAY, Color.WHITE, Color.WHITE, Color.BLACK,
        )

        val pictures = CardPictures(null, palette, ForgeFonts(RuntimeEnvironment.getApplication().assets))
        val subject = CardSubject("A short line.", "Novel", "Chapter 2")

        for (decor in CardDecor.entries) {
            for (paper in listOf(CardColor.PAPER, CardColor.NIGHT)) {
                val look = CardLook(ground = CardGround.PLAIN, tint = paper, decor = decor, frame = CardFrame.LINE)
                val colors = CardPress.compose(CardRecipe(look), subject, pictures).colors
                val contrast = contrastRatio(luminanceOf(colors.frame), luminanceOf(colors.ground))

                assertTrue("$decor on ${paper.value}: $contrast", contrast > 4.5)
            }
        }
    }
}
