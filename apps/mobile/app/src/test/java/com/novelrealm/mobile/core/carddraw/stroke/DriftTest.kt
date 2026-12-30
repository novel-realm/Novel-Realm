package com.novelrealm.mobile.core.carddraw.stroke

import org.junit.Assert.assertEquals
import org.junit.Test

class DriftTest {
    @Test
    fun theUnsignedStreamMatchesTheReferenceAcrossOverflow() {
        assertEquals(listOf(1144304738L, 1416247L, 958946056L, 627933444L, 2007157716L), stream(0))
        assertEquals(listOf(3093350482L, 166052715L, 1959330548L, 321813351L, 3277083196L), stream(3))
        assertEquals(listOf(3524353788L, 1924613307L, 3365584844L, 2199219949L, 3602660773L), stream(Int.MIN_VALUE))
        assertEquals(listOf(3021229367L, 1462745561L, 907344238L, 2201751233L, 2393365329L), stream(291))
    }

    @Test
    fun theCurveMirrorsNegativeCoordinatesAndInterpolatesAcrossTheSeam() {
        val curve = Drift(4, 1.9)
        assertEquals(0.2100995773087549, curve(-1.0), 0.0)
        assertEquals(curve(1.0), curve(-1.0), 0.0)
        assertEquals(-0.7841868734715405, curve(6.2), 0.0)
        assertEquals(0.607527933184631, curve(120.6), 0.0)
        assertEquals(0.8472723942250013, curve(121.6), 0.0)
    }

    private fun stream(seed: Int): List<Long> {
        val random = CardRandom(seed)

        return List(5) { (random() * 4294967296.0).toLong() }
    }
}
