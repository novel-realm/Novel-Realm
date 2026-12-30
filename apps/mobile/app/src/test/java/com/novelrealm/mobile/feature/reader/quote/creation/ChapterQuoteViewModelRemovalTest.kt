package com.novelrealm.mobile.feature.reader.quote.creation

import com.novelrealm.client.model.QuotePrintResponse
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.card.prints.image.cardFields
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.passage.chapterQuote
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.core.data.quotecreation.QuoteCreations
import com.novelrealm.mobile.core.data.quotecreation.QuoteOwner
import com.novelrealm.mobile.core.data.session.AccountKey
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.kept.OpenQuoteCard
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class ChapterQuoteViewModelRemovalTest {
    @get:Rule val main = MainDispatcherRule()

    private val recipe = CardRecipe(words = CardText(rewrite = "Rain"))
    private val response = quote(1, 3, 7, "The rain").let {
        val print = QuotePrintResponse(it.createdAt, 1350, 3, "card.jpg", "rain.jpg", recipe.cardFields(), 1080)

        it.copy(print = print, publishedPostId = 8)
    }

    private val kept = KeptQuote.of(response, QuoteRange.inBlock(0, 0, 8))
    private val deleted = mutableListOf<Long>()
    private val detached = mutableListOf<Long>()
    private val accounts = MutableStateFlow<AccountKey?>(AccountKey("mira"))
    private val api = FakeQuoteApi().apply { onDelete = { deleted += it } }
    private val quotes = QuoteRepository(api) { detached += it }
    private val anchors = AnchorRepository(FakeAnnotationAnchorApi())
    private val model by lazy { ChapterQuoteViewModel(7, quotes, anchors, QuoteOwner(accounts)) }

    private val chapter get() = model.uiState.value.keptQuotes

    @Test
    fun savingAgainOnReturningToTheChapterWaitsForThePreviousCancellation() = runTest {
        anchors.anchorsOf(7, kept.text)

        val firstReply = CompletableDeferred<Unit>()
        var saves = 0
        api.onCreate = { _, request ->
            if (++saves == 1) {
                firstReply.await()
                QuoteCreations.created(request)
            }

            if (deleted.isEmpty()) response else response.copy(id = 2L)
        }

        model.onAction(ChapterQuoteAction.Select(kept.range))
        model.onAction(ChapterQuoteAction.Save)

        val draft = chapter.quotes.single()
        model.onAction(ChapterQuoteAction.Remove(draft.id, fresh = true))
        model.onAction(ChapterQuoteAction.Leave)

        val reopened = ChapterQuoteViewModel(7, quotes, anchors)
        reopened.onAction(ChapterQuoteAction.Select(kept.range))
        reopened.onAction(ChapterQuoteAction.Save)
        firstReply.complete(Unit)

        assertEquals(listOf(1L), deleted)
        assertEquals(2L, reopened.uiState.value.keptQuotes.card?.quote?.id)
    }

    @Test
    fun undoAfterASlowFailedCreationGivesTheReaderTheSelectionToRetry() = runTest {
        val notice = removeWhileSaving()

        model.onAction(ChapterQuoteAction.NoticeEnded(notice, undo = true))

        assertEquals(kept.range, model.uiState.value.selection)
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message), model.uiState.value.error)
        assertEquals(emptyList<KeptQuote>(), chapter.quotes)
    }

    @Test
    fun savingAgainAfterASlowFailedCreationCannotOpenTheDiscardedDraft() = runTest {
        removeWhileSaving()
        api.onCreate = { _, _ -> response }

        model.onAction(ChapterQuoteAction.Select(kept.range))
        model.onAction(ChapterQuoteAction.Save)

        assertEquals(kept, chapter.card?.quote)
        assertEquals(listOf(kept), chapter.quotes)
    }

    @Test
    fun removingAQuoteWhoseSaveNeverGotItsAnswerDeletesItOnceTheServerAnswers() = runTest {
        val notice = removeWhileSaving()
        model.onAction(ChapterQuoteAction.NoticeEnded(notice, undo = false))
        api.onCreate = { _, request -> response.also { QuoteCreations.created(request) } }

        model.followQuotes()

        assertEquals(listOf(1L), deleted)
        assertEquals(emptyList<KeptQuote>(), chapter.quotes)
    }

    private suspend fun removeWhileSaving(): String {
        anchors.anchorsOf(7, kept.text)

        val reply = CompletableDeferred<Unit>()
        api.onCreate = { _, _ ->
            reply.await()

            throw IOException()
        }

        model.onAction(ChapterQuoteAction.Select(kept.range))
        model.onAction(ChapterQuoteAction.Save)

        val draft = chapter.quotes.single()
        model.onAction(ChapterQuoteAction.OpenCard(draft))
        model.onAction(ChapterQuoteAction.Remove(draft.id, fresh = false))
        reply.complete(Unit)

        return model.uiState.value.removals.single().notice.id
    }

    @Test
    fun selectingAKeptRangeOpensItsCardWithoutASave() = runTest {
        serve(response)
        model.onAction(ChapterQuoteAction.Select(kept.range))
        model.onAction(ChapterQuoteAction.Save)

        assertEquals(OpenQuoteCard(kept), chapter.card)
        assertNull(model.uiState.value.selection)
    }

    @Test
    fun savingAfterARemoteRemovalDuringUndoCreatesANewQuote() = runTest {
        remove()
        serve()
        api.onCreate = { _, _ -> response.copy(id = 2L) }

        model.onAction(ChapterQuoteAction.Select(kept.range))
        model.onAction(ChapterQuoteAction.Save)

        assertEquals(2L, chapter.card?.quote?.id)
        assertEquals(listOf(2L), chapter.quotes.map { it.id })
        assertEquals(emptyList<Long>(), deleted)
    }

    @Test
    fun undoAfterARefreshRestoresTheQuoteWithItsPhotoAndPublication() = runTest {
        val notice = remove()
        serve(response)

        assertEquals(emptyList<KeptQuote>(), chapter.quotes)
        assertNull(chapter.card)
        assertEquals(emptyList<Long>(), deleted)

        model.onAction(ChapterQuoteAction.NoticeEnded(notice, undo = true))

        val restored = chapter.quotes.single().source

        assertEquals(recipe, restored?.print?.recipe)
        assertEquals("rain.jpg", restored?.print?.photo)
        assertEquals("card.jpg", restored?.print?.imageUrl)
        assertEquals(8L, restored?.postId)
        assertEquals(emptyList<Long>(), deleted)
        assertEquals(emptyList<Long>(), detached)
    }

    @Test
    fun dismissalSendsTheDeletionAndDetachesThePublishedQuoteOnce() = runTest {
        val notice = remove()
        model.onAction(ChapterQuoteAction.NoticeEnded(notice, undo = false))
        model.onAction(ChapterQuoteAction.Leave)

        assertEquals(listOf(1L), deleted)
        assertEquals(listOf(1L), detached)
        assertEquals(emptyList<KeptQuote>(), chapter.quotes)
    }

    @Test
    fun aFailedDeletionRestoresTheLineAndReportsTheError() = runTest {
        api.onDelete = { throw IOException() }

        val notice = remove()
        model.onAction(ChapterQuoteAction.NoticeEnded(notice, undo = false))

        assertEquals(listOf(kept), chapter.quotes)
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message), model.uiState.value.failure?.message)
        assertEquals(emptyList<Long>(), detached)
    }

    @Test
    fun leavingAfterAnAccountChangeDoesNotSendThePreviousMembersDeletion() = runTest {
        remove()
        accounts.value = AccountKey("nox")
        model.onAction(ChapterQuoteAction.Leave)

        assertEquals(emptyList<Long>(), deleted)
        assertEquals(emptyList<Long>(), detached)
    }

    /** Follows the quotes of the chapter while the server lists [quotes]. */
    private suspend fun serve(vararg quotes: QuoteResponse) {
        anchors.anchorsOf(7, kept.text)
        api.onListInChapter = { quotes.map { quote -> chapterQuote(quote, 0, kept.text) } }
        model.followQuotes()
    }

    private suspend fun remove(): String {
        serve(response)
        model.onAction(ChapterQuoteAction.OpenCard(kept))
        model.onAction(ChapterQuoteAction.Remove(kept.id, fresh = false))

        return model.uiState.value.removals.single().notice.id
    }
}
