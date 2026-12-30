package com.novelrealm.mobile.core.carddraw.press

import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.core.carddraw.composition.light.Shade
import com.novelrealm.mobile.core.carddraw.picture.font.ForgeFonts
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.passage.CardPassage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CardPressTest {
    private val fonts = ForgeFonts(InstrumentationRegistry.getInstrumentation().targetContext.assets)
    private val palette = CardPalette(
        Color.BLUE, Color.CYAN, Color.BLACK, Color.GRAY, Color.WHITE, Color.WHITE, Color.BLACK,
    )

    private val pictures = CardPictures(null, palette, fonts)

    @Test
    fun aSavedSignatureCanIncludeTheChapterTitleWithItsNumber() {
        val passage = CardPassage("A line", 1, "Novel", null, 2, "Dawn", sourceNumber = 2.0)
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        val subject = CardSubject.from(passage, null, resources)

        assertTrue(subject.chapter.contains("2"))
        assertTrue(subject.titledChapter.contains(subject.chapter))
        assertTrue(subject.titledChapter.contains("Dawn"))
    }

    @Test
    fun everyRatioKeepsTheWholePassageInBounds() {
        val words = "The sun rose and the last stars faded.\n".repeat(14).take(500).trim()
        val subject = CardSubject(words, "Novel", "Chapter 2")

        for (style in CardStyle.entries) {
            for (ratio in CardRatio.entries) {
                val sheet = CardPress.compose(CardRecipe(style.look, ratio), subject, pictures)
                val label = "$style $ratio"

                assertEquals(label, words.length, sheet.words.last().range.end)
                assertTrue(label, sheet.textBox.left >= 0f && sheet.textBox.right <= CardPress.WIDTH)
                assertTrue(label, sheet.textBox.top >= 0f && sheet.textBox.bottom <= ratio.height)
            }
        }
    }

    @Test
    fun densePagesUseTheAvailableSpaceAndKeepTheSelectedSize() {
        val words = "The sun rose and the last stars faded. ".repeat(14).take(500)
        val subject = CardSubject(words, "Novel", "Chapter 2")

        for (style in listOf(CardStyle.PAGE, CardStyle.SILENCE)) {
            val recipe = CardRecipe(style.look, CardRatio.SQUARE)
            val smaller = recipe.copy(look = style.look.copy(size = .5f))
            val sheet = CardPress.compose(recipe, subject, pictures)

            assertTrue(sheet.size >= 40f)
            assertTrue(sheet.size > CardPress.compose(smaller, subject, pictures).size)
        }
    }

    @Test
    fun aPageWithoutChapterContextKeepsTheBlurButAddsNoSelectableWords() {
        val subject = CardSubject("A line of light.", "Novel", "Chapter 2")
        val sheet = CardPress.compose(CardRecipe(CardStyle.PAGE.look), subject, pictures)
        val bitmap = createBitmap(376, 470)
        val pixels = IntArray(bitmap.width * bitmap.height / 4)

        sheet.draw(Canvas(bitmap), CardPart.WORDS)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height / 4)

        assertEquals(4, sheet.words.size)
        assertTrue(pixels.any { Color.alpha(it) > 0 })
        bitmap.recycle()
    }

    @Test
    fun aWashThatStartsTransparentStillLiftsThePaperBehindDarkWords() {
        val target = createBitmap(10, 100)
        val canvas = Canvas(target)
        val colors = intArrayOf(Color.TRANSPARENT, Color.WHITE)
        val wash = Shade(CardBox(0f, 0f, 10f, 100f), false, colors)

        wash.draw(canvas)

        assertTrue(Color.alpha(target.getPixel(5, 0)) < 5)
        assertTrue(Color.alpha(target.getPixel(5, 99)) > 250)
        target.recycle()
    }

    @Test
    fun aLightMarkerOnAMonochromeWashHasDarkLetters() {
        val subject = CardSubject("Sunlight", "Novel", "Chapter 2")
        val look = CardRecipe().look.copy(ground = CardGround.MONOCHROME)
        val recipe = CardRecipe(look, words = CardText(marks = listOf(CardMark(0, 8))))
        val blue = palette.copy(second = 0xFF54ACD3.toInt(), mid = 0xFF1D3666.toInt())
        val sheet = CardPress.compose(recipe, subject, CardPictures(null, blue, fonts))
        val target = createBitmap(376, 470)
        val pixels = IntArray(target.width * target.height)

        sheet.draw(Canvas(target), CardPart.WORDS)
        target.getPixels(pixels, 0, target.width, 0, 0, target.width, target.height)

        assertTrue(pixels.contains(0xFF1B1714.toInt()))
        target.recycle()
    }

    @Test
    fun drawingTheWordsAloneKeepsTheRestTransparent() {
        val subject = CardSubject("The night was quiet.", "Novel", "Chapter 2")
        val sheet = CardPress.compose(CardRecipe(), subject, pictures)
        val target = createBitmap(376, 470)
        val canvas = Canvas(target)

        sheet.draw(canvas, CardPart.WORDS)

        assertEquals(Color.TRANSPARENT, target.getPixel(0, 0))

        sheet.draw(canvas)

        assertEquals(255, Color.alpha(target.getPixel(0, 0)))
        target.recycle()
    }

    @Test
    fun theSameSheetCanBeDrawnAtPreviewAndPrintSize() {
        val subject = CardSubject("A line of light.", "Novel", "Chapter 2")
        val sheet = CardPress.compose(CardRecipe(CardStyle.SILENCE.look), subject, pictures)
        val ground = sheet.colors.ground

        for (width in listOf(112, 376, 1080)) {
            val bitmap = createBitmap(width, width * 5 / 4)
            sheet.draw(Canvas(bitmap), CardPart.GROUND)

            val floor = bitmap.getPixel(width / 2, bitmap.height - 1)
            assertTrue("Width $width, floor $floor, ground $ground", floor != ground)
            assertEquals(255, Color.alpha(bitmap.getPixel(0, 0)))
            bitmap.recycle()
        }
    }

    @Test
    fun aCardKeepsItsSignatureOutOfThePassageEvenWhenDraggedTowardIt() {
        val subject = CardSubject("A light in the window.", "A very long title ".repeat(10), "Chapter 2")
        val recipe = CardRecipe(moved = CardMoves(creditY = -460))
        val sheet = CardPress.compose(recipe, subject, pictures)
        val box = requireNotNull(sheet.signatureBox)

        assertTrue(box.left >= 0 && box.right <= CardPress.WIDTH)
        assertTrue(box.bottom <= sheet.textBox.top || box.top >= sheet.textBox.bottom)
        assertEquals(null, CardPress.compose(recipe, subject, pictures, CardMode.TILE).signatureBox)
    }

    @Test
    fun aKeptPhraseRetainsItsOriginalOffsetsWhenTheOtherWordsAreHidden() {
        val subject = CardSubject("First one. Then two. Finally three.", "Novel", "Chapter 2")
        val recipe = CardRecipe(words = CardText(kept = CardRange(11, 20)))
        val sheet = CardPress.compose(recipe, subject, pictures)
        val whole = CardPress.compose(recipe, subject, pictures, CardMode.PHRASE)
        val tile = CardPress.compose(recipe, subject, pictures, CardMode.TILE)

        assertEquals(listOf("Then", "two."), sheet.words.map { it.text })
        assertEquals("Then", tile.words.first().text)
        assertEquals(6, whole.words.size)
        assertEquals(whole.words[2].range, sheet.words.first().range)
    }
}
