package com.novelrealm.mobile.core.carddraw.type.signature

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteBandTest {
    private val page = NoteBand(20f, 1060f)
    private val ink = NoteBand(-75f, 25f)

    @Test
    fun aNoteFitsBetweenThePassageAndTheSignatureWithoutMovingEither() {
        val slots = listOf(NoteBand(50f, 735f), NoteBand(915f, 1015f))
        val gap = page.place(150f, ink, slots)

        assertEquals(810f, gap.baseline(150f, ink), 0f)
        assertEquals(865f, gap.baseline(865f, ink), 0f)
        assertEquals(890f, gap.baseline(930f, ink), 0f)
    }

    @Test
    fun aTallNoteTakesTheLargestRemainingSpace() {
        val slots = listOf(NoteBand(300f, 900f), NoteBand(850f, 960f))
        val gap = page.place(1000f, NoteBand(-80f, 300f), slots)

        assertEquals(NoteBand(20f, 300f), gap)
    }
}
