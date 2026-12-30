package com.novelrealm.mobile.core.carddraw.stroke

import com.novelrealm.mobile.core.carddraw.press.CardContrast.brushInk
import org.junit.Assert.assertEquals
import org.junit.Test

class PenTilesTest {
    @Test
    fun aLongerSampleStillLeavesRoomForBothEndsOfTheCircle() {
        assertEquals(1f, tileScale(132f), 0f)
        assertEquals(193.2f, (176f + 56f) * tileScale(176f), 0.001f)
    }

    @Test
    fun theSameBrushMakesTheLettersLightOnRustAndDarkOnMint() {
        assertEquals(0xFFFFF9EE.toInt(), brushInk(0xFFC53E20.toInt()))
        assertEquals(0xFF1B1714.toInt(), brushInk(0xFF9FCFBA.toInt()))
    }
}
