package com.novelrealm.mobile.core.data.composer

import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PostDraftStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val store by lazy { PostDraftStore(folder.root, { null }, "outbox") }

    @Test
    fun erasingAnAccountAfterSignOutRemovesItsQueueAndImagesOnly() {
        val images = folder.newFolder("images")
        val picture = File(images, "mine.jpg").apply { createNewFile() }
        val other = File(images, "theirs.jpg").apply { createNewFile() }
        store.saveQueue(listOf(PostDraft(images = listOf(DraftImage(picture.path, 10, 10)))), "7")
        store.saveQueue(listOf(PostDraft(images = listOf(DraftImage(other.path, 10, 10)))), "70")

        store.erase("7")

        assertFalse(picture.exists())
        assertTrue(store.loadQueue("7").isEmpty())
        assertEquals(other.path, store.loadQueue("70").single().images.single().path)
        assertTrue(other.exists())
    }

    @Test
    fun aSlotThatHeldOnePostReadsAsAQueueOfIt() {
        val book = DraftBook("Les Marées d'Ardent", localNovelId = 3, chapterNumber = 12.0)
        val draft = PostDraft(text = "Brouillon", book = book)
        store.saveQueue(listOf(draft), "7")

        val slot = folder.root.listFiles().orEmpty().single { it.isFile }
        slot.writeText(Json.encodeToString(draft))

        assertEquals(listOf(draft), store.loadQueue("7"))
    }
}
