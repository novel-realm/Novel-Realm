package com.novelrealm.mobile.core.data.composer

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
    fun aDraftWrittenSinceTheUpdateWinsOverTheOneOfTheVersionBefore() = runTest {
        earlier.saveQueue(listOf(PostDraft(text = "D'avant")), OWNER.toString())
        store.save(pictured)

        assertEquals(pictured, store.load())
    }

    @Test
    fun aDraftWithNothingWorthKeepingIsForgotten() = runTest {
        store.save(pictured)

        store.save(PostDraft(book = DraftBook("Les Marées d'Ardent", localNovelId = 3)))

        assertNull(store.load())
    }

    @Test
    fun thePicturesOfAnAccountAreKnownWithoutItsSession() {
        store.save(pictured)

        assertEquals(listOf(File("/pictures/one.jpg")), ComposerDraftStore.pictures(drafts, OWNER))
        assertEquals(emptyList<File>(), ComposerDraftStore.pictures(drafts, owner = 8L))
    }
}
