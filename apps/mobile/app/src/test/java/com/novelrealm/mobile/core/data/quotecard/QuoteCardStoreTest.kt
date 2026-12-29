package com.novelrealm.mobile.core.data.quotecard

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuoteCardStoreTest {
    private val root = Files.createTempDirectory("cards").toFile()
    private val legacy = File(root, "quote-card-styles").apply { mkdirs() }
    private val store = QuoteCardStore(File(root, "cards"), File(root, "cache"), legacy, "id/1")
    private val card = QuoteCard(CardLook(CardTemplateId.LUEUR), CardRatio.STORY)

    @Test
    fun openingTheStoreKeepsItsCardsAndDropsTheOldStyles() {
        store.write(QuoteCardStore.quoteKey(4), card)

        val archive = store.open()

        assertEquals(mapOf("quote/4" to card), archive.cards)
        assertFalse(legacy.exists())
    }

    @Test
    fun savedLooksAreDedupedNewestFirstAndCappedAtTwelve() {
        CardTint.entries.take(4).forEach { store.saveLook(CardLook(CardTemplateId.VOILE, it)) }
        store.saveLook(CardLook(CardTemplateId.VOILE, CardTint.AUTO))

        assertEquals(CardLook(CardTemplateId.VOILE, CardTint.AUTO), store.open().looks.first())
        assertEquals(4, store.open().looks.size)

        CardTemplateId.entries.forEach { template ->
            CardTint.entries.forEach { store.saveLook(CardLook(template, it)) }
        }

        assertEquals(CardArchive.MAX_LOOKS, store.open().looks.size)
    }

    @Test
    fun anUnreadableFileIsSetAsideAndTheStoreStartsAgain() {
        store.write("quote/1", card)
        File(root, "cards").walkTopDown().first { it.name == "cards.json" }.writeText("{ broken")

        assertEquals(emptyMap<String, QuoteCard>(), store.open().cards)
        assertTrue(File(root, "cards").walkTopDown().any { it.name.endsWith(".bad") })
    }

    @Test
    fun aDraftWaitsBesideTheSavedCardUntilTheCardIsSaved() {
        val draft = card.copy(ratio = CardRatio.SQUARE)
        store.write("quote/1", card)
        store.draft("quote/1", draft)

        assertEquals(card, store.open().cards["quote/1"])
        assertEquals(draft, store.open().latest("quote/1"))

        store.write("quote/1", draft)

        assertEquals(emptyMap<String, QuoteCard>(), store.open().drafts)
        assertEquals(draft, store.open().latest("quote/1"))
    }

    @Test
    fun aDraftEqualToTheSavedCardIsNoDraftAndAnotherLeavesThatCardAsItWas() {
        store.write("quote/9", card)
        store.draft("quote/9", card)

        assertEquals(emptyMap<String, QuoteCard>(), store.open().drafts)

        val draft = card.copy(rewrite = "Autre")
        store.draft("quote/9", draft)

        assertEquals(mapOf("quote/9" to draft), store.open().drafts)
        assertEquals(mapOf("quote/9" to card), store.open().cards)
    }
}
