package com.novelrealm.mobile.core.carddraw.frame

import com.novelrealm.mobile.core.carddraw.press.CardBox
import org.junit.Assert.assertEquals
import org.junit.Test

class EtchingTest {
    @Test
    fun theEtchingEndsEachEdgeWithAnInwardQuarterCircle() {
        val corners = CardBox(56f, 56f, 1024f, 776f).corners()
        val right = KeyLine(corners[1], corners[2], 36.0, 1)

        assertEquals(92.0, right.edge.first().y, 1e-8)
        assertEquals(740.0, right.edge.last().y, 1e-8)
        assertEquals(1024.0, right.curve.first().x, 1e-8)
        assertEquals(740.0, right.curve.first().y, 1e-8)
        assertEquals(988.0, right.curve.last().x, 1e-8)
        assertEquals(776.0, right.curve.last().y, 1e-8)
    }
}
