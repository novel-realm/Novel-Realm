package com.novelrealm.mobile.core.carddraw.type.setting

import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.createBitmap
import com.novelrealm.mobile.core.carddraw.composition.layout.CardJob
import com.novelrealm.mobile.core.carddraw.composition.layout.CardRoom
import com.novelrealm.mobile.core.carddraw.picture.font.ForgeFonts
import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.carddraw.press.CardPart
import com.novelrealm.mobile.core.carddraw.press.CardPictures
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.press.CardSubject
import com.novelrealm.mobile.core.data.card.recipe.CardCredits
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.CardVoice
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
class BodyMeasureTest {
    private val palette = CardPalette(
        Color.BLUE, Color.CYAN, Color.BLACK, Color.GRAY, Color.WHITE, Color.WHITE, Color.BLACK,
    )

    private val pictures by lazy {
        CardPictures(null, palette, ForgeFonts(RuntimeEnvironment.getApplication().assets))
    }

    @Test
    fun aDoubleMarkOpensAndClosesLikeTheSingleOneInEveryVoice() {
        for (voice in CardVoice.entries) {
            assertEquals("$voice opens", weightAtTheFoot("‘", voice), weightAtTheFoot("“", voice), .06)
            assertEquals("$voice closes", weightAtTheFoot("’", voice), weightAtTheFoot("”", voice), .06)
        }
    }

    @Test
    fun theHandwrittenNoteOpensAndClosesItsQuotationMarksToo() {
        assertTrue(noteWeight("‘") > noteWeight("’"))
        assertTrue(noteWeight("“") > noteWeight("”"))
    }

    @Test
    fun linesMakeRoomForLettersThatStackTwoAccents() {
        for (voice in CardVoice.entries) {
            val plain = measure("BIEN LANG", voice)
            val french = measure("ÉTÉ, ÇA", voice)
            val vietnamese = measure("BIỂN LẠNG", voice)
            val letters = vietnamese.extent("BIỂN LẠNG")

            assertEquals("$voice", plain.metrics.leading, french.metrics.leading, 0f)
            assertTrue("$voice", vietnamese.metrics.leading > letters.endInclusive - letters.start)
        }
    }

    private fun measure(words: String, voice: CardVoice): BodyMeasure {
        val recipe = CardRecipe(CardStyle.SILENCE.look.copy(voice = voice))
        val job = CardJob(recipe, CardSubject(words, "Novel", "Chapter 2"), pictures, CardMode.FULL)

        return BodyMeasure(CardRoom(job), Passage(job))
    }

    private fun weightAtTheFoot(mark: String, voice: CardVoice): Double {
        val recipe = CardRecipe(CardStyle.SILENCE.look.copy(voice = voice))

        return lowerShare(inkByRow(mark, recipe))
    }

    private fun noteWeight(mark: String): Double {
        val recipe = CardRecipe(CardStyle.SILENCE.look, credits = CardCredits(note = mark))
        val rows = inkByRow("m", recipe)
        val word = inkByRow("m", recipe.copy(credits = CardCredits()))

        return lowerShare(IntArray(HEIGHT) { rows[it] - word[it] })
    }

    private fun inkByRow(words: String, recipe: CardRecipe): IntArray {
        val sheet = CardPress.compose(recipe, CardSubject(words, "Novel", "Chapter 2"), pictures)
        val target = createBitmap(WIDTH, HEIGHT)
        val pixels = IntArray(WIDTH * HEIGHT)

        sheet.draw(Canvas(target), CardPart.WORDS)
        target.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)
        target.recycle()

        return IntArray(HEIGHT) { row -> (0 until WIDTH).sumOf { Color.alpha(pixels[row * WIDTH + it]) } }
    }

    private fun lowerShare(rows: IntArray): Double {
        val top = rows.indexOfFirst { it > 0 }
        val bottom = rows.indexOfLast { it > 0 }
        val middle = (top + bottom) / 2

        return rows.drop(middle).sum().toDouble() / rows.sum()
    }
}
