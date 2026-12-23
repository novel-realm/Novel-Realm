package com.novelrealm.mobile.core.designsystem.theme

import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Accents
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
}
