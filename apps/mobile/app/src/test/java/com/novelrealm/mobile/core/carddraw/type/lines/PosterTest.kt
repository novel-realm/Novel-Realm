package com.novelrealm.mobile.core.carddraw.type.lines

import com.novelrealm.mobile.core.data.card.recipe.CardRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PosterTest {
    private val metrics = TypeMetrics(.7f, .5f, 1f, 220f)

    @Test
    fun anAccentPushesItsLineDownInEveryLanguage() {
        val plain = secondLine("NIGHT", "SEA")
        val french = secondLine("NIGHT", "ÉTÉ")

        assertTrue(french > plain)

        for (word in listOf("AÑO", "ÖDE", "ŻAR", "ŠUM", "ÅRE", "ЁЖ", "İL")) {
            assertEquals(word, french, secondLine("NIGHT", word), 0f)
        }
    }

    @Test
    fun twoAccentsOnOneLetterNeedMoreRoomThanOne() {
        assertTrue(secondLine("NIGHT", "BIỂN") > secondLine("NIGHT", "ÉTÉ"))
    }

    @Test
    fun aMarkUnderALetterClearsTheNextLineAsACommaDoes() {
        val comma = secondLine("NIGHT,", "SEA")

        assertEquals(comma, secondLine("LẠNG", "SEA"), 0f)
        assertEquals(comma, secondLine("LEÇ", "SEA"), 0f)
        assertEquals(secondLine("NIGHT", "SEA"), secondLine("NIGHT", "MƯA"), 0f)
    }

    /** The distance between the baselines of two words, each on its own line. */
    private fun secondLine(first: String, second: String): Float {
        val words = listOf(first, second).mapIndexed { index, text ->
            MeasuredWord(Token(text, CardRange(index, index + 1)), 2f, .25f)
        }

        val rows = Poster(words, metrics, capitals = true).fit(400f, 1000f, 1f).rows

        assertEquals(2, rows.size)

        return rows.last().baseline - rows.first().baseline
    }
}
