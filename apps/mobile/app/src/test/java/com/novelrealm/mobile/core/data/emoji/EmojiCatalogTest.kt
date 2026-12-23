package com.novelrealm.mobile.core.data.emoji

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val TAB = "\t"

private val FIXTURE = sequenceOf(
    listOf("😂", "smileys", "", "visage riant aux larmes|joie|larmes|rire", "face with tears of joy"),
    listOf("👍", "people", "👍🏻 👍🏼 👍🏽 👍🏾 👍🏿", "pouce vers le haut|+1|OK", "thumbs up"),
    listOf("🫩", "smileys", "", "visage avec des cernes|fatigué", "face with bags under eyes"),
    listOf("broken line"),
    listOf("🔥", "unknown", "", "feu|flamme", "fire"),
).map { it.joinToString(TAB) }

class EmojiCatalogTest {

    @Test
    fun readsTheEmojiTheDeviceDrawsWithTheirTones() {
        val catalog = EmojiCatalog.parse(FIXTURE) { it != "🫩" && it != "👍🏿" }

        assertEquals(listOf("😂", "👍"), catalog.entries.map { it.emoji })
        assertEquals(listOf("👍🏻", "👍🏼", "👍🏽", "👍🏾"), catalog.entries[1].variants)
        assertEquals("pouce vers le haut", catalog.entries[1].name)
        assertEquals(listOf("+1", "OK"), catalog.entries[1].keywords)
    }

    @Test
    fun namesAnEmojiInFrenchOnlyWhenTheAppIsInFrench() {
        val entry = EmojiCatalog.parse(FIXTURE) { true }.entries.first()

        assertEquals("visage riant aux larmes", entry.nameIn(Locale.CANADA_FRENCH))
        assertEquals("face with tears of joy", entry.nameIn(Locale.US))
        assertEquals("face with tears of joy", entry.nameIn(Locale.GERMANY))
    }

    @Test
    fun findsTheBaseEntryOfAVariant() {
        val catalog = EmojiCatalog.parse(FIXTURE) { true }

        assertEquals("👍", catalog.entryOf("👍🏽")?.emoji)
        assertNull(catalog.entryOf("🔥"))
    }
}
