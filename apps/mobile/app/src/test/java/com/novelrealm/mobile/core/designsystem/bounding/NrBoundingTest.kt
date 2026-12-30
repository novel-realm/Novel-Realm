package com.novelrealm.mobile.core.designsystem.bounding

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NrBoundingTest {
    private val density = Density(1f)
    private val words = Rect(100f, 100f, 300f, 200f)

    @Test
    fun aFingerNearTheEndCornerTakesTheHandleRatherThanTheWords() {
        val held = NrBounding(words, sizable = true)

        assertTrue(held.holdsHandle(Offset(307f, 207f), density))
        assertTrue(held.holdsHandle(Offset(290f, 200f), density))
        assertFalse(held.holdsHandle(words.center, density))
    }

    @Test
    fun whatCannotBeResizedHasNoHandle() {
        assertFalse(NrBounding(words).holdsHandle(words.bottomRight, density))
    }
}
