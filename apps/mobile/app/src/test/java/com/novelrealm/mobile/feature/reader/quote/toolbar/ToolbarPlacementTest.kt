package com.novelrealm.mobile.feature.reader.quote.toolbar

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

class ToolbarPlacementTest {
    private val spacing = ToolbarSpacing(gap = 4f, clearanceBelow = 64f, edgeMargin = 12f)
    private val area = Size(400f, 800f)
    private val toolbar = IntSize(200, 56)

    @Test
    fun theToolbarSitsAboveTheSelectionCentredOnIt() {
        val placement = spacing.place(caret(150f, 300f), caret(250f, 340f), area, toolbar)

        assertEquals(ToolbarPlacement(Offset(100f, 240f), above = true), placement)
    }

    @Test
    fun withoutRoomAboveItGoesBelowTheEndHandle() {
        val placement = spacing.place(caret(150f, 20f), caret(250f, 60f), area, toolbar)

        assertEquals(ToolbarPlacement(Offset(100f, 144f), above = false), placement)
    }

    @Test
    fun aboveTheSelectionItKeepsItsMarginFromTheTopOfTheScreen() {
        assertEquals(ToolbarPlacement(Offset(100f, 12f), above = true),
            spacing.place(caret(150f, 72f), caret(250f, 72f), area, toolbar))
        assertEquals(ToolbarPlacement(Offset(100f, 155f), above = false),
            spacing.place(caret(150f, 71f), caret(250f, 71f), area, toolbar))
    }

    @Test
    fun aSelectionThatFillsTheScreenTakesItOnItsFirstLines() {
        val placement = spacing.place(caret(150f, 20f), caret(250f, 700f), area, toolbar)

        assertEquals(ToolbarPlacement(Offset(100f, 104f), above = false), placement)
    }

    @Test
    fun aSelectionThatRunsPastTheScreenKeepsItInsideTheMargins() {
        val scrolledIn = spacing.place(caret(150f, -300f), caret(250f, 900f), area, toolbar)
        val scrolledDown = spacing.place(caret(150f, 900f), caret(250f, 940f), area, toolbar)

        assertEquals(12f, scrolledIn.offset.y)
        assertEquals(732f, scrolledDown.offset.y)
    }

    @Test
    fun itKeepsItsMarginFromEitherSideOfTheScreen() {
        assertEquals(12f, spacing.place(caret(0f, 300f), caret(10f, 300f), area, toolbar).offset.x)
        assertEquals(188f, spacing.place(caret(390f, 300f), caret(400f, 300f), area, toolbar).offset.x)
    }

    @Test
    fun aToolbarWiderThanTheRoomBetweenTheMarginsIsCentred() {
        val placement = spacing.place(caret(0f, 300f), caret(10f, 300f), Size(210f, 800f), toolbar)

        assertEquals(5f, placement.offset.x)
    }

    private fun caret(x: Float, top: Float) = Rect(x, top, x, top + 20f)
}
