package com.novelrealm.mobile.core.carddraw.picture.analysis

import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import org.junit.Assert.assertEquals
import org.junit.Test

class CalmPlaceTest {
    @Test
    fun choosesTheQuieterThirdAndBreaksTiesAtTheTop() {
        assertEquals(CardPlace.TOP, calmPlace(sample(0, 0)))
        assertEquals(CardPlace.BOTTOM, calmPlace(sample(255, 0)))
        assertEquals(CardPlace.TOP, calmPlace(sample(0, 255)))
    }

    @Test
    fun prefersTheTopWhenTheDifferenceIsWithinFivePercent() {
        assertEquals(CardPlace.TOP, calmPlace(sample(104, 100)))
        assertEquals(CardPlace.BOTTOM, calmPlace(sample(106, 100)))
    }

    private fun sample(top: Int, bottom: Int) = PictureSample(54, 96, IntArray(54 * 96) { index ->
        val level = if (index < 54 * 48) top else bottom

        if (index % 2 == 0) level * 0x010101 else 0
    })
}
