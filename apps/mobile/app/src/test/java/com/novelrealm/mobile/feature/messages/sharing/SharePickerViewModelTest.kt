package com.novelrealm.mobile.feature.messages.sharing

import java.io.IOException
import com.novelrealm.client.api.QuoteCardApi
import com.novelrealm.client.model.MessageKind
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.communitypick.AwaitNovelLink
import com.novelrealm.mobile.core.data.communitypick.CommunityPickRepository
import com.novelrealm.mobile.core.data.communitypick.SeededNovel
import com.novelrealm.mobile.core.data.communitypick.linkChapter
import com.novelrealm.mobile.core.data.communitypick.linkNovel
import com.novelrealm.mobile.core.data.communitypick.readNovel
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.core.data.passage.quotePage
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.lang.reflect.Proxy
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

private const val NOVEL_ID = 19L

private val Book = ShareBook(NOVEL_ID, "Shadow Slave", null)

@OptIn(ExperimentalCoroutinesApi::class)
class SharePickerViewModelTest {
    @get:Rule val main = MainDispatcherRule(StandardTestDispatcher())

    private val quotes = FakeQuoteApi().apply {
        onList = { _, _ ->
            quotePage(listOf(quote(5, NOVEL_ID, 101, "La mer se tut.")), totalElements = 1, totalPages = 1)
        }
    }

    /** What the picker asked of the sync and of the link lane, in order. */
    private val steps = mutableListOf<String>()

    private lateinit var fixture: DatabaseFixture
    private lateinit var tides: SeededNovel

    /** The phone: « Les Marées d'Ardent » read to its chapter 3; the link lane gives it the server's ids when asked. */
    private suspend fun TestScope.viewModel(links: Boolean = true): SharePickerViewModel {
        fixture = DatabaseFixture.open()
        tides = fixture.readNovel("Les Marées d'Ardent", 5, read = 3)

        val cards = Proxy.newProxyInstance(QuoteCardApi::class.java.classLoader, arrayOf(QuoteCardApi::class.java)) {
            _, _, _ -> error("The picker reads no card")
        } as QuoteCardApi

        val picks = CommunityPickRepository(fixture.handler)
        val link = AwaitNovelLink(picks, { novelId ->
            steps += "link"

            if (links) {
                fixture.linkNovel(novelId, 70)
                fixture.linkChapter(tides.chapter(3).id, 703)
            }
        }, { steps += "flush" }, budget = 1.seconds)

        advanceUntilIdle()

        return SharePickerViewModel(QuoteRepository(quotes, cards), picks, link)
    }

    private var quotesFailure: IOException? = null

    @Test
    fun theSearchOfAChosenBookLooksForAChapter() {
        assertEquals(R.string.messages_share_search_novel, searchLabel(MessageKind.CHAPTER, null))
        assertEquals(R.string.messages_share_search_chapter, searchLabel(MessageKind.CHAPTER, Book))
        assertEquals(R.string.messages_share_search_quote, searchLabel(MessageKind.QUOTE, null))
    }

    @Test
    fun theNovelsAndTheChaptersOfThePhoneListTheLastOneReadFirst() = runTest {
        val model = viewModel()

        model.onAction(SharePickerAction.Kind(MessageKind.CHAPTER))
        main.dispatcher.scheduler.advanceUntilIdle()

        val novels = model.uiState.value

        model.onAction(SharePickerAction.Book(novels.rows.single().book))
        main.dispatcher.scheduler.advanceUntilIdle()

        val chapters = model.uiState.value

        assertEquals(listOf(tides.chapter(3).id), novels.recent.map { it.book?.chapterId })
        assertEquals(listOf(tides.novel.id), novels.rows.map { it.book?.novelId })
        assertEquals((5 downTo 1).map { tides.chapter(it).id }, chapters.rows.map { it.book?.chapterId })
        assertEquals(listOf(tides.chapter(3).id), chapters.rows.filter { it.current }.map { it.book?.chapterId })
        assertFalse(chapters.loading)
        assertNull(chapters.error)
    }

    @Test
    fun aChapterPickedFlushesTheSyncThenLinksTheNovelAndSendsTheServersIds() = runTest {
        val model = viewModel()

        model.onAction(SharePickerAction.Kind(MessageKind.CHAPTER))
        main.dispatcher.scheduler.advanceUntilIdle()
        model.onAction(SharePickerAction.Pick(model.uiState.value.recent.single()))
        main.dispatcher.scheduler.advanceUntilIdle()

        val card = model.uiState.value.picked

        assertEquals(listOf("flush", "link"), steps)
        assertEquals(listOf(70L, 703L), listOf(card?.novelId, card?.chapterId))
        assertEquals("Les Marées d'Ardent" to 3, card?.novelTitle to card?.chapterNumber)
    }

    @Test
    fun aNovelTheServerCannotLinkIsNotSentAndSaysSo() = runTest {
        val model = viewModel(links = false)

        model.onAction(SharePickerAction.Kind(MessageKind.NOVEL))
        main.dispatcher.scheduler.advanceUntilIdle()
        model.onAction(SharePickerAction.Pick(model.uiState.value.rows.single()))
        main.dispatcher.scheduler.advanceUntilIdle()

        assertNull(model.uiState.value.picked)
        assertFalse(model.uiState.value.linking)
        assertEquals(UiText.Resource(R.string.ui_community_link_pending), model.uiState.value.unlinked?.message)

        model.onAction(SharePickerAction.Retry)
        main.dispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf("flush", "link", "flush", "link"), steps)

        model.onAction(SharePickerAction.Search("ardent"))

        assertNull(model.uiState.value.unlinked)
    }

    @Test
    fun theQuotesOfTheServerListAsTheyCame() = runTest {
        val model = viewModel()

        model.onAction(SharePickerAction.Kind(MessageKind.QUOTE))
        main.dispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf(UiText.Raw("La mer se tut.")), model.uiState.value.rows.map { it.label })
        assertEquals(5L, model.uiState.value.rows.single().card?.quoteId)
    }

    @Test
    fun aRetryTakesUpThePageOfQuotesThatFailed() = runTest {
        val model = viewModel()
        val pages = mutableListOf<Int>()

        quotes.onList = { _, page ->
            pages += page
            quotesFailure?.let { throw it }
            quotePage(listOf(quote(5L + page, NOVEL_ID, 101, "La mer se tut.")), totalElements = 2,
                totalPages = 2)
        }

        model.onAction(SharePickerAction.Kind(MessageKind.QUOTE))
        main.dispatcher.scheduler.advanceUntilIdle()
        quotesFailure = IOException("offline")
        model.onAction(SharePickerAction.More)
        main.dispatcher.scheduler.advanceUntilIdle()

        val failed = model.uiState.value
        quotesFailure = null
        model.onAction(SharePickerAction.Retry)
        main.dispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, failed.rows.size)
        assertEquals(listOf(0, 1, 1), pages)
        assertEquals(2, model.uiState.value.rows.size)
        assertNull(model.uiState.value.error)
    }
}
