package com.novelrealm.mobile.core.data.anchor

import com.novelrealm.client.api.AnnotationAnchorApi
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.testing.ServerStub
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

private const val CHAPTER_ID = 7L
private const val READ_ABOVE = 5
private const val TEXT = "Alpha.\nBravo.\nCharlie."
private const val ANCHOR_JSON = """{"annotationId":9,"kind":"COMMENT","chapterId":7,"novelId":1,"blockIndex":1,
"textHash":"a1","prevHash":"b2","nextHash":null,"blockCount":1,"rangeHash":null,"excerpt":"Bravo.","novelRef":null,
"chapterRef":null}"""

class AnchorRepositoryTest {

    @Test
    fun aChapterIsHashedOncePerTextAndKeptForTheReader() = runTest {
        val repository = AnchorRepository(FakeAnnotationAnchorApi(), StandardTestDispatcher(testScheduler))

        val first = repository.anchorsOf(CHAPTER_ID, TEXT)
        val again = repository.anchorsOf(CHAPTER_ID, TEXT)
        val edited = repository.anchorsOf(CHAPTER_ID, "$TEXT\nDelta.")

        assertSame(first, again)
        assertNotSame(first, edited)
        assertSame(edited, repository.cached(CHAPTER_ID))
        assertEquals(listOf(blockHash("Alpha."), blockHash("Bravo."), blockHash("Charlie.")), first.hashes)
    }

    @Test
    fun aChapterStillShownKeepsItsAnchorsHoweverManyAreHashedAboveIt() = runTest {
        val repository = AnchorRepository(FakeAnnotationAnchorApi(), StandardTestDispatcher(testScheduler))
        val shown = repository.anchorsOf(CHAPTER_ID, TEXT)

        repeat(READ_ABOVE) { repository.anchorsOf(CHAPTER_ID + 1 + it, "Another text $it.") }

        assertSame(shown, repository.cached(CHAPTER_ID))
        assertSame(shown, repository.anchorsOf(CHAPTER_ID, TEXT))
    }

    @Test
    fun aChapterNeverHashedHasNoAnchorsInMemory() {
        assertNull(AnchorRepository(FakeAnnotationAnchorApi()).cached(CHAPTER_ID))
    }

    @Test
    fun theAnchorOfAnAnnotationIsAskedWithoutRevealingItsSpoiler() = runTest {
        val server = ServerStub(ANCHOR_JSON)
        val retrofit = Retrofit.Builder()
            .baseUrl("http://localhost/")
            .client(OkHttpClient.Builder().addInterceptor(server).build())
            .addConverterFactory(Json { ignoreUnknownKeys = true }.asConverterFactory("application/json".toMediaType()))
            .build()

        val anchor = AnchorRepository(retrofit.create(AnnotationAnchorApi::class.java)).annotation(9).dataOrNull()

        assertEquals("GET /api/passages/annotations/9/anchor?reveal=false", server.line())
        assertEquals(StoredAnchor(1, "a1", "b2", null, excerpt = "Bravo."), anchor?.let(StoredAnchor::of))
    }
}
