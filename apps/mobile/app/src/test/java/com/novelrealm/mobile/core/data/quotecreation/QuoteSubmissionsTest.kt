package com.novelrealm.mobile.core.data.quotecreation

import com.novelrealm.client.model.CreateQuoteRequest
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.composer.LocalDraftStore
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import java.net.HttpURLConnection.HTTP_GONE
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val CHAPTER = 7L
private val WORDS = CreateQuoteRequest(blockIndex = 0, startOffset = 0, endOffset = 4, text = "Rain", textHash = "a")

/** The « Citer » whose answer never comes. Each [phone] is the app started again on the same device. */
class QuoteSubmissionsTest {
    @get:Rule val folder = TemporaryFolder()

    private var account: Long? = 1L
    private var lost: suspend () -> Unit = {}
    private val made = mutableMapOf<String?, Long>()
    private val deleted = mutableListOf<Long>()

    /** Works before its answer is [lost], once per key. */
    private val api = FakeQuoteApi().apply {
        onCreate = { chapter, request ->
            val id = made.getOrPut(keys.last()) { made.size + 1L }
            lost()

            if (id in deleted) throw refusal(HTTP_GONE, "RESOURCE_GONE")

            QuoteCreations.created(request)
            quote(id, 3, chapter, request.text.orEmpty())
        }

        onDelete = { deleted += it }
    }

    @Test
    fun aSaveTheAppWasKilledDuringIsSentAgainOnceUnderItsKey() = runTest {
        lost = { awaitCancellation() }
        backgroundScope.launch { phone().keep(CHAPTER, WORDS) }
        runCurrent()
        lost = {}

        phone().counts()
        phone().counts()

        assertEquals(2, api.keys.size)
        assertEquals(1, made.size)
        assertEquals(emptyList<Long>(), deleted)
    }

    @Test
    fun aQuoteTakenBackWithoutAnAnswerIsDeletedWhenTheQuotesAreRead() = runTest {
        lost = { throw IOException() }

        val phone = phone()
        phone.submissions.open(CHAPTER, WORDS)
        phone.submissions.cancel(CHAPTER, WORDS)
        phone.counts()
        assertEquals(emptyList<Long>(), deleted)
        lost = {}

        phone().counts()
        phone().counts()

        assertEquals(1, made.size)
        assertEquals(listOf(1L), deleted)
    }

    @Test
    fun aSaveTheEndOfTheSessionRefusedWaitsForTheMemberToSignIn() = runTest {
        lost = {
            account = null

            throw refusal(HTTP_UNAUTHORIZED, "UNAUTHORIZED")
        }

        val phone = phone()
        phone.keep(CHAPTER, WORDS)
        phone.submissions.failed(CHAPTER, WORDS)
        lost = {}
        account = 2L
        phone.counts()
        assertEquals(1, api.keys.size)
        account = 1L

        phone.counts()

        assertEquals(2, api.keys.size)
        assertEquals(1, made.size)
    }

    @Test
    fun aFailureTheReaderWasToldIsSentAgainOnlyByThem() = runTest {
        lost = { throw IOException() }

        val phone = phone()
        phone.keep(CHAPTER, WORDS)
        phone.submissions.failed(CHAPTER, WORDS)
        lost = {}
        phone.counts()
        phone().counts()
        assertEquals(1, api.keys.size)

        val again = phone.keep(CHAPTER, WORDS)

        assertEquals(1, made.size)
        assertTrue((again as ApiResult.Success).data.created)
    }

    @Test
    fun theSameWordsMakeAnotherQuoteOnceTheOneOfTheLostAnswerIsDeleted() = runTest {
        lost = { throw IOException() }

        val phone = phone()
        phone.keep(CHAPTER, WORDS)
        lost = {}
        phone.delete(1L)

        val again = phone.keep(CHAPTER, WORDS)

        assertEquals(2L, (again as ApiResult.Success).data.quote.id)
    }

    private fun TestScope.phone(): QuoteRepository {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { account }

        return QuoteRepository(api, unusedApi(), submissions = QuoteSubmissions { drafts })
    }
}
