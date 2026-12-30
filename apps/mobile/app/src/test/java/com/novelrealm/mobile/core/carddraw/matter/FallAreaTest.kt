package com.novelrealm.mobile.core.carddraw.matter

import com.novelrealm.mobile.core.carddraw.press.CardBox
import com.novelrealm.mobile.core.carddraw.stroke.InkPoint
import org.junit.Assert.assertEquals
import org.junit.Test

class FallAreaTest {
    private val area = FallArea(CardBox(84f, 300f, 996f, 900f), 1350f)

    @Test
    fun theWeatherFadesOverNinetyUnitsOnAllSidesOfTheText() {
        assertEquals(0.26, area.opacity(84.0, 300.0), 0.0)
        assertEquals(0.26, area.opacity(500.0, 450.0), 0.0)
        assertEquals(0.63, area.opacity(39.0, 945.0), 1e-8)
        assertEquals(1.0, area.opacity(1000.0, 210.0), 0.0)
    }

    @Test
    fun theStarsStillFollowTheSeedAfterTheFaintStarsAndTheSkippedOnes() {
        val sky = StarField(area)
        val bright = mutableListOf<InkPoint>()
        sky.scatter(density(0.55f)) { _, _, _ -> }
        sky.shine { point, _, _ -> bright.add(point) }

        assertEquals(6, bright.size)
        assertEquals(InkPoint(98.5383253544569, 1256.2406128062867), bright.first())
        assertEquals(InkPoint(265.49063846468925, 1173.4798392886296), bright.last())
    }

    @Test
    fun aFullPageOfTextLeavesNoRoomForBrightStars() {
        val sky = StarField(FallArea(CardBox(84f, 90f, 996f, 980f), 1080f))
        var count = 0
        sky.shine { _, _, _ -> count++ }

        assertEquals(0, count)
    }
}
