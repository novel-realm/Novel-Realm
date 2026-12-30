package com.novelrealm.mobile.core.carddraw.decor

import com.novelrealm.mobile.core.carddraw.stroke.InkPoint
import org.junit.Assert.assertEquals
import org.junit.Test

class TendrilTest {
    @Test
    fun theUpperVineCurvesBackTowardTheTopOfTheRelic() {
        val stem = Tendril(InkPoint(170.0, 544.0), -0.35, 230.0, 0.8)

        assertEquals(41, stem.points.size)
        assertEquals(267.6819919703386, stem.points[20].x, 1e-10)
        assertEquals(530.536782709248, stem.points[20].y, 1e-10)
        assertEquals(282.43420332923955, stem.points.last().x, 1e-10)
        assertEquals(576.0698234547177, stem.points.last().y, 1e-10)
    }
}
