package com.novelrealm.mobile.core.carddraw.type.lines

import com.novelrealm.mobile.core.data.card.recipe.CardRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineBreakerTest {
    private val metrics = TypeMetrics(.72f, .52f, 1.14f, 122f)
    private val word = MeasuredWord(Token("word", CardRange(0, 4)), 2f, .25f)

    @Test
    fun aLongWordStaysOnOneLineEvenBelowThePreferredMinimum() {
        val block = LineBreaker(listOf(word.copy(width = 60f)), metrics).fit(900f, 800f, .46f, 2f)

        assertEquals(1, block.rows.size)
        assertTrue(block.rows.single().width <= 900)
        assertTrue(block.size in 13f..15f)
    }

    @Test
    fun balancingKeepsTheLineCountButAvoidsAnOrphan() {
        val block = LineBreaker(List(7) { word }, metrics).measure(1100f, 500f, 100f)

        assertEquals(listOf(4, 7), block.rows.map { it.end })
        assertTrue(block.height <= 500f)
    }

    @Test
    fun aParagraphStartsBelowTheRegularBaseline() {
        val words = listOf(word, word.copy(token = word.token.copy(paragraph = true)))
        val rows = LineBreaker(words, metrics).measure(900f, 500f, 100f).rows

        assertEquals(2, rows.size)
        assertTrue(rows.last().baseline - rows.first().baseline > 114f)
    }

    @Test
    fun theInitialReservesTheFirstThreeLinesOnly() {
        val face = metrics.copy(initial = Initial("W", 3f, 1f))
        val block = LineBreaker(List(12) { word }, face).measure(900f, 540f, 100f)

        assertEquals(listOf(100f, 100f, 100f, 0f), block.rows.map { it.indent })
        assertTrue(block.rows.all { it.width + it.indent <= 900f })
    }

    @Test
    fun adjacentIdeographsHaveNoInsertedSpace() {
        val glyph = word.copy(width = 1f, token = Token("山", CardRange(0, 1), spaced = false))
        val rows = LineBreaker(List(12) { glyph }, metrics).flow(600f, 100f)

        assertEquals(listOf(6, 12), rows.map { it.end })
        assertEquals(600f, rows.first().width, 0f)
    }

    @Test
    fun aPosterSpendsTheWidthOfEachLineAndNeverLosesAWord() {
        val block = Poster(List(11) { word }, metrics, true).fit(910f, 800f, 1f)

        assertEquals(0, block.rows.first().start)
        assertEquals(11, block.rows.last().end)
        assertTrue(block.rows.all { it.width == 910f })
        assertTrue(block.height <= 800f)
    }
}
