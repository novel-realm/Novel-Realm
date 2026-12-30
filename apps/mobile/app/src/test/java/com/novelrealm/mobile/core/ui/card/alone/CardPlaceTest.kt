package com.novelrealm.mobile.core.ui.card.alone

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardPlaceTest {
    private val phone = AloneRoom(Size(412f, 914f), top = 50f, bottom = 800f, margin = 8f)

    @Test
    fun theCardStandsALittleAboveTheMiddleAtTheSidesOfThePhone() {
        val card = phone.place(4 / 5f)

        assertEquals(396f, card.width, .01f)
        assertEquals(495f, card.height, .01f)
        assertEquals(440f, card.center.y, 1f)
    }

    @Test
    fun aTallCardStaysBetweenTheBars() {
        val card = AloneRoom(Size(360f, 600f), top = 40f, bottom = 500f, margin = 8f).place(9 / 16f)

        assertTrue(card.top >= 40f && card.bottom <= 500f)
        assertEquals(9 / 16f, card.width / card.height, .001f)
    }

    @Test
    fun onlyATallCardShrinksToStayAwayFromTheBars() {
        val room = AloneRoom(Size(412f, 914f), 102f..764f, Density(1f))
        val story = room.place(9 / 16f)

        assertEquals(phone.place(4 / 5f), room.place(4 / 5f))
        assertEquals(126f, story.top, 1f)
        assertEquals(740f, story.bottom, 1f)
    }
}
