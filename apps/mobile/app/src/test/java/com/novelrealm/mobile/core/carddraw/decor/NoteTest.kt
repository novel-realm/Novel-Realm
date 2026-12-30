package com.novelrealm.mobile.core.carddraw.decor

import com.novelrealm.mobile.core.carddraw.stroke.InkPoint
import org.junit.Assert.assertEquals
import org.junit.Test

class NoteTest {
    @Test
    fun theHookBendsFromTheNoteTowardsTheLastMark() {
        val start = InkPoint(800.0, 1060.0)
        val end = InkPoint(750.0, 940.0)
        val curve = hookCurve(start, end)

        assertEquals(start, curve.first())
        assertEquals(InkPoint(788.2, 994.5), curve[15])
        assertEquals(end, curve.last())
    }
}
