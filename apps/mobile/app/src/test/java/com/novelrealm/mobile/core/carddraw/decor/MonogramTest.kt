package com.novelrealm.mobile.core.carddraw.decor

import org.junit.Assert.assertEquals
import org.junit.Test

class MonogramTest {
    @Test
    fun theRelicKeepsTheWholeInitialEvenOutsideTheBasicPlane() {
        assertEquals("S", firstLetter("Shadow Slave"))
        assertEquals("𠀀", firstLetter("𠀀一"))
        assertEquals("", firstLetter(""))
    }

    @Test
    fun theFirstTwoCapitalizedWordsShareTheSeal() {
        assertEquals(listOf("L", "M"), initials("Lord of the Mysteries"))
        assertEquals(listOf("S"), initials("Summer"))
        assertEquals(listOf("风", "雪"), initials("风 雪"))
    }

    @Test
    fun theWornEdgeNeverEscapesTheStamp() {
        val edge = wornEdge()

        assertEquals(241, edge.size)
        assertEquals(0, edge.count { it.x !in 0.0..122.0 || it.y !in 0.0..122.0 })
    }
}
