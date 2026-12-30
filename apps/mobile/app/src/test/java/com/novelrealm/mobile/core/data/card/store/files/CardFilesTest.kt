package com.novelrealm.mobile.core.data.card.store.files

import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CardFilesTest {
    @get:Rule val temp = TemporaryFolder()

    private val files by lazy { CardFiles.of(temp.root, temp.root, 1L) }

    @Test
    fun interruptedWriteKeepsTheCommittedFile() {
        val target = files.card("22")
        target.atomicWrite { it.write("previous".toByteArray()) }

        assertThrows(IOException::class.java) {
            target.atomicWrite {
                it.write(1)

                throw IOException("Interrupted write")
            }
        }

        assertEquals("previous", target.readText())
        assertEquals(listOf(target), files.cards.listFiles()?.toList())
    }

    @Test
    fun aDamagedCardAndANewerDraftRemainOnDiskWithoutAffectingOtherQuotes() {
        val good = StoredCard(CardPrint(recipe = CardRecipe()))
        val later = CardDraft(CardRecipe(schema = CardRecipe.SCHEMA + 1))

        files.saveCard("5", good)
        files.card("9").writeText("{broken")
        files.saveDraft("5", later)

        assertNull(files.saved("9"))
        assertNull(files.pending("5"))
        assertEquals(good, files.saved("5"))
        assertEquals("{broken", files.card("9").readText())
        assertTrue(files.draft("5").isFile)

        files.saveCard("9", good)
        files.saveDraft("5", null)

        assertEquals("{broken", files.cards.listFiles()?.single { it.extension == "kept" }?.readText())
        assertTrue(files.drafts.listFiles().orEmpty().single().name.endsWith(".kept"))
    }

    @Test
    fun unreadableCardsKeepTheirAssetsUntilReferencesCanBeChecked() {
        val photo = files.photo("unknown")
        val image = files.image("unknown")
        photo.atomicWrite { it.write(1) }
        image.atomicWrite { it.write(1) }
        files.card("3").atomicWrite { it.write("broken".toByteArray()) }

        files.sweep(Long.MAX_VALUE, emptyList())

        assertTrue(photo.exists())
        assertTrue(image.exists())
    }

    @Test
    fun onlyUnusedAssetsFromAnEarlierRunCanLeaveThePhone() {
        val saved = CardPrint(recipe = CardRecipe(), local = "saved", photo = "mine")
        val sent = saved.copy(local = "sending", photo = "earlier")
        files.saveCard("1", StoredCard(saved))
        files.saveDraft("2", CardDraft(CardRecipe(), "pending"))

        val retained = listOf(files.image("saved"), files.photo("mine"), files.photo("pending"),
            files.image("sending"), files.photo("earlier"))
        val unused = listOf(files.image("unused"), files.photo("unused"))
        (retained + unused).forEach { file -> file.atomicWrite { it.write(1) } }

        files.sweep(0, listOf(sent))
        assertTrue(unused.all { it.exists() })

        files.sweep(Long.MAX_VALUE, listOf(sent))

        assertTrue(retained.all { it.exists() })
        assertFalse(unused.any { it.exists() })
    }

    @Test
    fun oneMemberCannotSeeAnotherMembersPhotosOrCards() {
        val other = CardFiles.of(temp.root, temp.root, 2L)
        files.saveCard("5", StoredCard(CardPrint(recipe = CardRecipe())))
        files.photo("same").atomicWrite { it.write(1) }

        assertNull(other.saved("5"))
        assertFalse(other.photo("same").exists())
        assertNull(other.original("../1"))
    }
}
