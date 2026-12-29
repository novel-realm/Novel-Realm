package com.novelrealm.mobile.core.designsystem.actionpill

import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Test

private const val PIXELS_PER_DP = 2

class PillFitTest {
    private val names = listOf(63, 152, 85)

    @Test
    fun theNamesSitBesideTheirIconsWhenThePillHasItsRoom() {
        assertEquals(PillFit(PillArrangement.Beside, side = 21), fit(names, dp = 299))
        assertEquals(PillFit(PillArrangement.Beside, side = 21), fit(names, dp = 800))
    }

    @Test
    fun aRoomALittleNarrowerTightensTheSidesFirst() {
        assertEquals(PillFit(PillArrangement.Beside, side = 20), fit(names, dp = 296))
        assertEquals(PillFit(PillArrangement.Beside, side = 12), fit(names, dp = 272))
    }

    @Test
    fun theNamesGoUnderTheirIconsOnceTheSidesCannotGiveMore() {
        assertEquals(PillFit(PillArrangement.Under, side = 21), fit(names, dp = 271))
    }

    @Test
    fun eachActionTakesItsLineWhenTheNamesAloneOverflowARow() {
        val twiceAsLarge = names.map { it * 2 }

        assertEquals(PillArrangement.Under, fit(twiceAsLarge, dp = 387).arrangement)
        assertEquals(PillFit(PillArrangement.Listed, side = 21), fit(twiceAsLarge, dp = 296))
    }

    @Test
    fun aShortNameUnderItsIconStillCountsForAWholeTouchTarget() {
        val shortNames = List(5) { 24 }

        assertEquals(PillFit(PillArrangement.Under, side = 12), fit(shortNames, dp = 5 * 48 + 8))
        assertEquals(PillArrangement.Listed, fit(shortNames, dp = 5 * 48 + 7).arrangement)
    }

    private fun fit(names: List<Int>, dp: Int): PillFit =
        Density(PIXELS_PER_DP.toFloat()).fitPill(names, room = dp * PIXELS_PER_DP)
}
