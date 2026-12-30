package com.novelrealm.mobile.feature.forge.frame

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ForgeFrameTest {
    private val phone = DpSize(412.dp, 915.dp)
    private val insets = ForgeInsets(top = 50.dp, bottom = 24.dp, keyboard = 0.dp)

    @Test
    fun thePanelKeepsItsHeightAndTheCardTakesTheRest() {
        val frame = frame()
        val card = frame.stage(foot = 0).card(CardRatio.PORTRAIT, byItself = false)

        assertEquals(226.dp, frame.panel)
        assertTrue(card.left >= 17.5f && card.right <= 394.5f)
        assertTrue(card.top >= 110f && card.bottom <= 915f - (frame.panelFoot + frame.panel).value)
    }

    @Test
    fun largerLettersTakeSomeOfTheCard() {
        val large = frame(scale = 2f)

        assertEquals(339.dp, large.panel)
        assertTrue(large.stage(0).tools.height >= 160f)
    }

    @Test
    fun aSmallPhoneKeepsACardToLookAt() {
        val frame = frame(DpSize(320.dp, 560.dp))

        assertTrue(frame.panel in 120.dp..<226.dp)
        assertEquals(160f, frame.stage(0).tools.height, 1f)
    }

    @Test
    fun aShortSplitWindowSharesSpaceBetweenTheCardAndTheScrollablePanel() {
        val window = DpSize(360.dp, 360.dp)
        val bars = ForgeInsets(top = 28.dp, bottom = 48.dp, keyboard = 0.dp)
        val frame = ForgeFrame(window, bars, Density(1f, 2f))

        for (ratio in CardRatio.entries) {
            val card = frame.stage(0).card(ratio, byItself = false)

            assertTrue(card.height >= 48f)
            assertTrue(card.top >= 84f)
            assertTrue(card.bottom <= (window.height - frame.panelFoot - frame.panel).value)
        }

        assertTrue(frame.panel >= 48.dp)
    }

    @Test
    fun theKeyboardLiftsThePanel() {
        val lifted = ForgeFrame(phone, insets.copy(keyboard = 300.dp), Density(1f))

        assertEquals(300.dp, lifted.panelFoot)
        assertTrue(lifted.stage(0).tools.bottom < frame().stage(0).tools.bottom)
    }

    @Test
    fun theCardAloneStandsAboveItsButtons() {
        val card = frame().stage(foot = 100).card(CardRatio.STORY, byItself = true)

        assertTrue(card.bottom <= 915f - 100f && card.top >= 50f)
        assertTrue(Rect(0f, 0f, 412f, 915f).contains(card.center))
    }

    private fun frame(window: DpSize = phone, scale: Float = 1f) = ForgeFrame(window, insets, Density(1f, scale))
}
