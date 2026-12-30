package com.novelrealm.mobile.core.carddraw.type.setting

import com.novelrealm.mobile.core.carddraw.type.lines.MeasuredWord
import com.novelrealm.mobile.core.carddraw.type.lines.Row
import com.novelrealm.mobile.core.carddraw.type.lines.Token
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import org.junit.Assert.assertEquals
import org.junit.Test

class LetteringTest {
    @Test
    fun theFirstLogicalWordKeepsItsSpaceWhenItMovesToTheRight() {
        val words = listOf(
            MeasuredWord(Token("فتح", CardRange(0, 3), spaced = false), 2f, .25f),
            MeasuredWord(Token("الباب", CardRange(4, 9)), 3f, .25f),
        )

        val placed = Row(0, 2, 525f, 100f, 100f).position(words, 0f)

        assertEquals("الباب", placed.first().token.text)
        assertEquals(325f, placed.last().x, 0f)
        assertEquals(525f, placed.last().right, 0f)
    }

    @Test
    fun unspacedTargetsMeetAtTheEdgeOfEachCharacter() {
        val words = listOf("东", "西").mapIndexed { i, text ->
            MeasuredWord(Token(text, CardRange(i, i + 1), spaced = false), 1f, .25f)
        }

        val row = Row(0, 2, 100f, 50f, 50f)
        val targets = SetLine(row.baseline, row.size, 60f, row.position(words, 12f)).targets()

        assertEquals(targets.first().box.right, targets.last().box.left, 0f)
        assertEquals(2, targets.last().range.end)
    }
}
