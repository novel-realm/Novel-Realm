package com.novelrealm.mobile.core.data.composer

import com.novelrealm.client.model.ChapterRefResponse
import com.novelrealm.client.model.GifResponse
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.passage.CardPassage
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val OWNER = 7L

@OptIn(ExperimentalCoroutinesApi::class)
class ComposerDraftStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val drafts = LocalDraftStore(CoroutineScope(UnconfinedTestDispatcher()), { folder.root }) { OWNER }
    private val earlier by lazy { PostDraftStore(folder.newFolder("composer"), { OWNER.toString() }, "draft") }
    private val store by lazy { ComposerDraftStore(drafts.open(), earlier) }
    private val pictured = PostDraft(text = "Deux pages", images = listOf(DraftImage("/pictures/one.jpg", 10, 10)))

    @Test
    fun theQuoteKeepsItsChapterThroughTheDraftAndTheQueue() = runTest {
        val chapter = ChapterRefResponse("half", 12, "4.5".toBigDecimal(), 6, "Half")
        val passage = CardPassage("Words", 3, "Book", null, 6, chapter.title, chapterRef = chapter)
        val recipe = CardRecipe(words = CardText(rewrite = "A different line"))
        val print = CardPrint(recipe = recipe, photo = "photo.jpg", local = "card")
        val draft = PostDraft(card = DraftCard(7, passage, print))

        store.save(draft)

        val restored = requireNotNull(store.load())
        earlier.saveQueue(listOf(restored), OWNER.toString())

        assertEquals(draft, earlier.loadQueue(OWNER.toString()).single())
    }

    @Test
    fun reopeningTheDraftKeepsTheGifAndTheIdentitiesOfSelectedReaders() = runTest {
        val draft = PostDraft(text = "Hello @Mira", mentions = mapOf(7L to "Mira"),
            gif = GifResponse(100, "book", "preview", "url", 200))

        store.save(draft)

        val reopened = ComposerDraftStore(drafts.open(), earlier)

        assertEquals(draft, reopened.load())
    }

    @Test
    fun aDraftWrittenSinceTheUpdateWinsOverTheOneOfTheVersionBefore() = runTest {
        earlier.saveQueue(listOf(PostDraft(text = "D'avant")), OWNER.toString())
        store.save(pictured)

        assertEquals(pictured, store.load())
    }

    @Test
    fun aNovelAloneWaitsForWordsAndOnlyAnEmptyDraftIsForgotten() = runTest {
        val book = PostDraft(book = DraftBook("Dracula", localNovelId = 3))
        store.save(book)

        assertEquals(book, store.load())
        assertEquals(false, book.canPublish)

        store.save(PostDraft())

        assertNull(store.load())
    }

    @Test
    fun thePicturesOfAnAccountAreKnownWithoutItsSession() {
        store.save(pictured)

        assertEquals(listOf(File("/pictures/one.jpg")), ComposerDraftStore.pictures(drafts, OWNER))
        assertEquals(emptyList<File>(), ComposerDraftStore.pictures(drafts, owner = 8L))
    }
}
