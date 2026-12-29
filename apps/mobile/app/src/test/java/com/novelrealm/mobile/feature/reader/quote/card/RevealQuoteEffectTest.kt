package com.novelrealm.mobile.feature.reader.quote.card

import org.junit.Assert.assertEquals
import org.junit.Test

class RevealQuoteEffectTest {
    @Test
    fun aTallSelectionKeepsItsLastLineAboveTheCardWhenOnlyOneLineFits() {
        assertEquals(-12f, revealDistance(-180f, 80f, 72f, 92f))
        assertEquals(0f, revealDistance(42f, 92f, 72f, 92f))
    }

    @Test
    fun thePageMovesOnlyAsFarAsTheQuoteNeedsAtEitherEdge() {
        assertEquals(0f, revealDistance(72f, 610f, 72f, 610f))
        assertEquals(90f, revealDistance(340f, 700f, 72f, 610f))
        assertEquals(-32f, revealDistance(40f, 170f, 72f, 610f))
        assertEquals(10f, revealDistance(-80f, 620f, 72f, 610f))
    }
}
