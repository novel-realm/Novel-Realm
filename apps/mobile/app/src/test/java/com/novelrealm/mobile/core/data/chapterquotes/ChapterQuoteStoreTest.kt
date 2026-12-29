package com.novelrealm.mobile.core.data.chapterquotes

import com.novelrealm.client.model.ChapterQuoteResponse
import com.novelrealm.client.model.CreateQuoteRequest
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.mobile.core.data.anchor.blockHash
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.QuoteChange
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.passage.inChapter
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.di.quoteReads
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val CHAPTER = 12L
private const val QUOTE = 31L
private const val WORDS = "The blue sea"

class ChapterQuoteStoreTest {
    private val api = FakeQuoteApi()
    private val entries = MutableStateFlow(1)
    private val posts = MutableSharedFlow<PostChange>()
    private val gone = mutableListOf<Long>()
    private var account: Long? = 1L
    private val row = ChapterQuoteResponse(blockIndex = 2, startOffset = 0, endOffset = WORDS.length,
        quote = quote(QUOTE, 1, CHAPTER, WORDS).copy(publishedPostId = 5L), textHash = blockHash(WORDS),
        prevHash = null, nextHash = null, rangeHash = null, endBlockIndex = null)
    private val request = CreateQuoteRequest(blockIndex = 2, startOffset = 0, endOffset = WORDS.length,
        textHash = row.textHash, text = WORDS)

    private fun repository(db: DatabaseFixture) = QuoteRepository(api, unusedApi(),
        ChapterQuoteStore(db.handler, { account }, Json, quoteReads(entries, posts))) { gone += it }

    @Test
    fun returningToTheOpenChapterDropsAQuoteRemovedElsewhereWhileTheAppWasInTheBackground() = runTest {
        val quotes = repository(DatabaseFixture.open())
        val shown = mutableListOf<List<ChapterQuoteResponse>>()
        val changes = mutableListOf<QuoteChange>()

        api.onListInChapter = { listOf(row) }

        backgroundScope.launch { quotes.changed.collect { changes.add(it) } }
        backgroundScope.launch { quotes.inChapter(CHAPTER).collect { shown.add(it) } }
        runCurrent()
        assertEquals(listOf(row), shown.last())

        api.onListInChapter = { throw IOException("offline") }
        entries.value++
        runCurrent()
        assertEquals(listOf(row), shown.last())
        assertEquals(emptyList<QuoteChange>(), changes)

        api.onListInChapter = { emptyList() }
        entries.value++
        runCurrent()
        assertEquals(emptyList<ChapterQuoteResponse>(), shown.last())
        assertEquals(listOf(QuoteChange(QUOTE, deleted = true)), changes)
        assertEquals(listOf(QUOTE), gone)
    }

    @Test
    fun aQuotePublishedOrWithdrawnOverItsChapterFollowsItsPost() = runTest {
        val quotes = repository(DatabaseFixture.open())
        val shown = mutableListOf<List<ChapterQuoteResponse>>()
        val private = row.copy(quote = row.quote.copy(publishedPostId = null))
        api.onListInChapter = { listOf(private) }

        backgroundScope.launch { quotes.inChapter(CHAPTER).collect { shown.add(it) } }
        runCurrent()
        assertEquals(listOf(private), shown.last())

        api.onListInChapter = { listOf(row) }
        posts.emit(PostChange.Replied(8, 1))
        runCurrent()
        assertEquals(listOf(private), shown.last())

        posts.emit(PostChange.Published(socialPost(5, kind = SocialPostKind.QUOTE)))
        runCurrent()
        assertEquals(listOf(row), shown.last())

        api.onListInChapter = { listOf(private) }
        posts.emit(PostChange.Withdrawn(5))
        runCurrent()
        assertEquals(listOf(private), shown.last())
    }

    @Test
    fun reopeningOfflineKeepsOnlyTheQuotesOfTheMemberAndChapterThatWereRead() = runTest {
        val db = DatabaseFixture.open()
        api.onListInChapter = { listOf(row) }

        assertEquals(row, repository(db).inChapter(CHAPTER).first { it.isNotEmpty() }.single())

        api.onListInChapter = { throw IOException("offline") }

        val reopened = repository(db)

        assertEquals(listOf(row), reopened.inChapter(CHAPTER).first())
        assertEquals(emptyList<ChapterQuoteResponse>(), reopened.inChapter(CHAPTER + 1).first())
        assertEquals(0, db.dirtySignals)

        account = 2L
        assertNull(reopened.inChapter(CHAPTER).firstOrNull())
    }

    @Test
    fun aCreationAndADeletionFromAnotherScreenUpdateTheReaderAndSurviveReopening() = runTest {
        val db = DatabaseFixture.open()
        val quotes = repository(db)
        val shown = mutableListOf<List<ChapterQuoteResponse>>()
        api.onListInChapter = { throw IOException("offline") }
        api.onCreate = { _, _ -> row.quote }
        backgroundScope.launch { quotes.inChapter(CHAPTER).collect { shown.add(it) } }
        runCurrent()

        quotes.keep(CHAPTER, request)
        runCurrent()

        assertEquals(listOf(row), repository(db).inChapter(CHAPTER).first())

        quotes.delete(QUOTE)
        runCurrent()

        assertEquals(listOf(emptyList(), listOf(row), emptyList()), shown)
        assertEquals(listOf(QUOTE), gone)
        assertEquals(emptyList<ChapterQuoteResponse>(), repository(db).inChapter(CHAPTER).first())
    }

    @Test
    fun thePhoneShowsTheCacheBeforeASlowAnswerAndDropsAQuoteRemovedOnAnotherPhone() = runTest {
        val db = DatabaseFixture.open()
        val quotes = repository(db)
        api.onCreate = { _, _ -> row.quote }
        quotes.keep(CHAPTER, request)

        val pending = CompletableDeferred<List<ChapterQuoteResponse>>()
        api.onListInChapter = { pending.await() }

        val shown = mutableListOf<List<ChapterQuoteResponse>>()

        backgroundScope.launch { quotes.inChapter(CHAPTER).collect { shown.add(it) } }
        runCurrent()
        assertEquals(listOf(listOf(row)), shown)

        pending.complete(emptyList())
        runCurrent()
        assertEquals(listOf(listOf(row), emptyList()), shown)
    }

    @Test
    fun reopeningDuringDeletionHidesTheQuoteEvenWhenTheServerStillListsIt() = runTest {
        val quotes = repository(DatabaseFixture.open())
        val slow = CompletableDeferred<Unit>()
        api.onDelete = { slow.await() }
        api.onListInChapter = { listOf(row) }
        quotes.inChapter(CHAPTER).first { it.isNotEmpty() }

        val deletion = launch { quotes.delete(QUOTE) }
        runCurrent()

        val shown = mutableListOf<List<ChapterQuoteResponse>>()
        backgroundScope.launch { quotes.inChapter(CHAPTER).collect { shown.add(it) } }
        runCurrent()
        assertEquals(listOf(emptyList<ChapterQuoteResponse>()), shown)

        slow.complete(Unit)
        deletion.join()
        runCurrent()
        assertEquals(listOf(emptyList<ChapterQuoteResponse>()), shown)
    }

    @Test
    fun aFailedDeletionRestoresTheQuoteInEveryOpenReader() = runTest {
        val quotes = repository(DatabaseFixture.open())
        val slow = CompletableDeferred<Unit>()
        api.onDelete = {
            slow.await()

            throw IOException("offline")
        }

        api.onListInChapter = { listOf(row) }
        quotes.inChapter(CHAPTER).first { it.isNotEmpty() }

        val shown = mutableListOf<List<ChapterQuoteResponse>>()
        backgroundScope.launch { quotes.inChapter(CHAPTER).collect { shown.add(it) } }
        runCurrent()

        launch { quotes.delete(QUOTE) }
        runCurrent()
        slow.complete(Unit)
        runCurrent()

        assertEquals(listOf(listOf(row), emptyList(), listOf(row)), shown)
    }

    @Test
    fun aReadThatRacedADeletionCannotPutItBackEvenForOneFrame() = runTest {
        val quotes = repository(DatabaseFixture.open())
        val stale = CompletableDeferred<List<ChapterQuoteResponse>>()
        val shown = mutableListOf<List<ChapterQuoteResponse>>()
        api.onListInChapter = { stale.await() }

        backgroundScope.launch { quotes.inChapter(CHAPTER).collect { shown.add(it) } }
        runCurrent()

        quotes.delete(QUOTE)
        api.onListInChapter = { emptyList() }
        stale.complete(listOf(row))
        runCurrent()

        assertEquals(listOf(emptyList<ChapterQuoteResponse>()), shown)
    }

    @Test
    fun aReaderOpenedBeforeTheAccountSwitchCannotStartFollowingTheNextMember() = runTest {
        val db = DatabaseFixture.open()
        val quotes = repository(db)
        api.onListInChapter = { listOf(row) }
        account = 2L

        val previous = quotes.inChapter(CHAPTER)

        account = 1L
        assertNull(previous.firstOrNull())
        assertEquals(row, quotes.inChapter(CHAPTER).first { it.isNotEmpty() }.single())
    }

    @Test
    fun aSlowReaderDoesNotOverwriteTheDeletionAnotherReaderAlreadyFetched() = runTest {
        val db = DatabaseFixture.open()
        val quotes = repository(db)
        val stale = CompletableDeferred<List<ChapterQuoteResponse>>()
        api.onListInChapter = { stale.await() }

        val shown = mutableListOf<List<ChapterQuoteResponse>>()
        backgroundScope.launch { quotes.inChapter(CHAPTER).collect { shown.add(it) } }
        runCurrent()

        api.onListInChapter = { emptyList() }
        backgroundScope.launch { quotes.inChapter(CHAPTER).collect {} }
        runCurrent()

        stale.complete(listOf(row))
        runCurrent()

        assertEquals(listOf(emptyList<ChapterQuoteResponse>()), shown)
    }

    @Test
    fun anAnswerToThePreviousMemberLeavesTheOpenDatabaseAlone() = runTest {
        val db = DatabaseFixture.open()
        val quotes = repository(db)
        val pending = CompletableDeferred<Unit>()
        api.onCreate = { _, _ ->
            pending.await()
            row.quote
        }

        val saving = async { quotes.keep(CHAPTER, request) }
        runCurrent()

        account = 2L
        pending.complete(Unit)
        saving.await()
        account = 1L
        api.onListInChapter = { throw IOException("offline") }

        assertEquals(emptyList<ChapterQuoteResponse>(), quotes.inChapter(CHAPTER).first())
    }
}
