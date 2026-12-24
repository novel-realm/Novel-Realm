package com.novelrealm.mobile.core.designsystem.theme

import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Accents
import com.novelrealm.mobile.loadorder.freshClasses
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccentPaletteTest {

    @Test
    fun everyProfileColourHasItsOwnShades() {
        assertEquals(6, AccentPalette.named.values.toSet().size)
    }

    @Test
    fun aNameTheAppDoesNotKnowGivesNoColour() {
        assertNull(AccentPalette.find("teal"))
        assertNull(AccentPalette.find(null))
    }

    @Test
    fun eachColourKeepsTheShadesOfItsName() {
        assertEquals(Accents.crimson, AccentPalette.find("crimson"))
        assertEquals(Accents.ember, AccentPalette.find("ember"))
        assertEquals(Accents.amber, AccentPalette.find("amber"))
        assertEquals(Accents.emerald, AccentPalette.find("emerald"))
        assertEquals(Accents.azure, AccentPalette.find("azure"))
        assertEquals(Accents.violet, AccentPalette.find("violet"))
    }

    @Test
    fun theProfileFindsItsColoursAfterACoverReadThemFirst() {
        val classes = freshClasses()
        Class.forName(Accents::class.java.name, true, classes)

        val companion = Class.forName(AccentPalette::class.java.name, true, classes).getField("Companion").get(null)
        val named = companion.javaClass.getMethod("getNamed").invoke(companion) as Map<*, *>

        assertEquals(AccentPalette.named.mapValues { (_, palette) -> palette.toString() },
            named.mapValues { (_, palette) -> palette.toString() })
    }
}
