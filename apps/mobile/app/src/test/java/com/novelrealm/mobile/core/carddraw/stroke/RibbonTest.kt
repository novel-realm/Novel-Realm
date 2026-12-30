package com.novelrealm.mobile.core.carddraw.stroke

import org.junit.Assert.assertEquals
import org.junit.Test

class RibbonTest {
    @Test
    fun aVaryingWidthFollowsTheNormalAndComesBackInReverseOrder() {
        val points = listOf(InkPoint(0.0, 0.0), InkPoint(3.0, 4.0), InkPoint(6.0, 8.0))
        val edges = ribbonEdges(points) { 10 * (1 - it) }

        assertEquals(listOf(InkPoint(-4.0, 3.0), InkPoint(1.0, 5.5), points.last(),
            points.last(), InkPoint(5.0, 2.5), InkPoint(4.0, -3.0)), edges)
    }

    @Test
    fun aRepeatedPointDoesNotMakeTheOutlineInfinite() {
        val point = InkPoint(2.0, 3.0)
        val edges = ribbonEdges(listOf(point, point)) { 4.0 }

        assertEquals(List(4) { point }, edges)
    }
}
