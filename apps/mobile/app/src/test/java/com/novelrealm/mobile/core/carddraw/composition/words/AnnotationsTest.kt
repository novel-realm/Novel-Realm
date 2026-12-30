package com.novelrealm.mobile.core.carddraw.composition.words

import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.createBitmap
import com.novelrealm.mobile.core.carddraw.picture.font.ForgeFonts
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.carddraw.press.CardPart
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.press.CardSubject
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val WIDTH = 1080
private const val HEIGHT = 1350
private const val WORDS = "Écho, thousand\ngypsy flights"
private const val OPAQUE = 255
private const val PALE = 200
private const val EDGE = 3
private const val TOLERATED = 200

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AnnotationsTest {
    private val palette = CardPalette(
        Color.BLUE, Color.CYAN, Color.BLACK, Color.GRAY, Color.WHITE, Color.WHITE, Color.BLACK,
    )

    private val pictures by lazy {
        CardPictures(null, palette, ForgeFonts(RuntimeEnvironment.getApplication().assets))
    }

    @Test
    fun lettersTurnedPaleByADarkHighlighterStandWhollyOnIt() {
        for (voice in CardVoice.entries) assertCovered(voice, CardPen.MARKER)
    }

    @Test
    fun thePenDrawnOnADarkHighlighterStandsWhollyOnItToo() {
        for (voice in CardVoice.entries) assertCovered(voice, CardPen.MARKER_AND_PEN)
    }

    private fun assertCovered(voice: CardVoice, pen: CardPen) {
        val pixels = marked(voice, pen)
        val pale = pixels.indices.filter { Color.alpha(pixels[it]) == OPAQUE && Color.green(pixels[it]) > PALE }
        val outside = pale.count { index ->
            listOf(-EDGE, EDGE).any { Color.alpha(pixels[index + it * WIDTH]) < OPAQUE }
        }

        assertTrue("$voice has no pale letter", pale.size > 100)
        assertTrue("$voice: $outside of ${pale.size} outside", outside * TOLERATED < pale.size)
    }

    private fun marked(voice: CardVoice, pen: CardPen): IntArray {
        val look = CardLook(
            ground = CardGround.PLAIN,
            tint = CardColor.PAPER,
            voice = voice,
            mark = CardColor("#6B2A4A"),
            markStrength = 100,
        )

        val recipe = CardRecipe(look, words = CardText(marks = listOf(CardMark(0, WORDS.length, pen))))
        val sheet = CardPress.compose(recipe, CardSubject(WORDS, "Novel", "Chapter 2"), pictures)
        val target = createBitmap(WIDTH, HEIGHT)
        val pixels = IntArray(WIDTH * HEIGHT)

        sheet.draw(Canvas(target), CardPart.WORDS)
        target.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)

        return pixels
    }
}
