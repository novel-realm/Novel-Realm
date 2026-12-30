package com.novelrealm.mobile.feature.settings.about

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LicensesScreenTest {
    private val cards = File("src/main/assets/cards")

    @Test
    fun listsOneLicensePerFontFamilyAndNeverOpensAFontAsText() {
        val fonts = cards.resolve("fonts")
        val families = fonts.listFiles().orEmpty().filter(File::isDirectory)

        assertEquals(9, families.size)
        assertTrue(fonts.resolve("OFL.txt").readText().contains("SIL OPEN FONT LICENSE Version 1.1"))

        for (family in families) {
            val license = family.resolve("Copyright.txt")

            assertEquals(family.name, licenseName(license.entry))
            assertTrue(license.readText().contains("SIL Open Font License"))
            assertTrue(family.listFiles().orEmpty().any { it.extension in setOf("ttf", "otf") })
        }

        assertNull(licenseName("assets/cards/fonts/Newsreader/Newsreader.ttf"))
        assertNull(licenseName("assets/cards/fonts/OFL.txt"))
    }

    @Test
    fun recognizesBothCompleteAndSharedFontLicensesByFamily() {
        assertEquals("Example", licenseName("assets/reader/fonts/example/OFL.txt"))
        assertEquals("EB Garamond", licenseName("assets/cards/fonts/EB Garamond/Copyright.txt"))
        assertNull(licenseName("assets/reader/fonts/example/README.txt"))
    }

    @Test
    fun eachPaintingHasAMuseumRecordInTheList() {
        val credits = cards.resolve("credits").listFiles().orEmpty()

        assertEquals(6, credits.size)

        for (credit in credits) {
            val text = credit.readText()

            assertEquals(credit.nameWithoutExtension, licenseName(credit.entry))
            assertTrue(text.contains("CC0"))
            assertTrue(text.contains("https://"))
        }

        assertNull(licenseName("assets/cards/paintings/north-cape.webp"))
    }

    private val File.entry get() = relativeTo(File("src/main")).invariantSeparatorsPath
}
