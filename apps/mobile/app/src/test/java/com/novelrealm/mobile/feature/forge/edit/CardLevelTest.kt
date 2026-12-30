package com.novelrealm.mobile.feature.forge.edit

import com.novelrealm.mobile.core.data.card.recipe.CardLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardLevelTest {
    private val look = CardLook()

    @Test
    fun aLevelTheCardChoosesRestsWithoutAPercentage() {
        assertNull(CardLevel.DIM.percent(look))
        assertEquals(.5f, CardLevel.SPLIT.knob(look), 0f)
        assertNull(CardLevel.SIZE.percent(look))
    }

    @Test
    fun theHeightOfThePictureReadsOnItsOwnScale() {
        assertEquals(0, CardLevel.SPLIT.percent(CardLevel.SPLIT.set(look, .1f)))
        assertEquals(100, CardLevel.SPLIT.percent(CardLevel.SPLIT.set(look, .9f)))
        assertEquals(50, CardLevel.SPLIT.percent(look.copy(split = .51f)))
    }

    @Test
    fun aSizeNearItsNaturalOneIsTheNaturalOne() {
        assertEquals(1f, CardLevel.SIZE.set(look, 1.02f).size, 0f)
        assertEquals(1.04f, CardLevel.SIZE.set(look, 1.04f).size, 0f)
    }

    @Test
    fun twoFingersGoFurtherThanTheSlider() {
        val wide = CardLevel.SIZE.set(look, 3f)

        assertEquals(2f, wide.size, 0f)
        assertEquals(1.5f, CardLevel.SIZE.knob(wide), 0f)
        assertEquals(200, CardLevel.SIZE.percent(wide))
    }
}
