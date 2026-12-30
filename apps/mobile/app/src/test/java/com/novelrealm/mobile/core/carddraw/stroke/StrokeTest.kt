package com.novelrealm.mobile.core.carddraw.stroke

import com.novelrealm.mobile.core.carddraw.press.TypedLine
import com.novelrealm.mobile.core.carddraw.press.TypedRun
import com.novelrealm.mobile.core.carddraw.press.TypedText
import org.junit.Assert.assertEquals
import org.junit.Test

class StrokeTest {
    @Test
    fun theOpenLoopPassesItsStartingPointAndLiftsAtTheTop() {
        val run = TypedRun(84f, 320f)
        val line = TypedLine(410f, 420f, listOf(run))
        val path = loop(Stroke(run, line, 40.0, 0), 4)

        assertEquals(91, path.size)
        assertEquals(101.33600102257893, path.first().x, 1e-10)
        assertEquals(358.2493093449312, path[24].y, 1e-10)
        assertEquals(266.10417687586937, path[45].x, 1e-10)
        assertEquals(334.1990698297006, path.last().y, 1e-10)
    }

    @Test
    fun theBrushUsesTheLineEndAndCountsRunsAcrossLines() {
        val runs = listOf(TypedRun(84f, 320f), TypedRun(351f, 420f))
        val first = TypedLine(410f, 420f, runs)
        val text = TypedText(40f, 96f, listOf(first, first.copy(y = 506f)))
        val strokes = mutableListOf<Stroke>()
        text.strokes(strokes::add)

        assertEquals(listOf(false, true, false, true), strokes.map { it.last })
        assertEquals(listOf(0, 1, 2, 3), strokes.map { it.index })
    }
}
