package com.novelrealm.mobile.feature.messages.sharing

import com.novelrealm.client.model.MessageKind
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.store.cards.CardStore
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.core.data.communitypick.AwaitNovelLink
import com.novelrealm.mobile.core.data.communitypick.CommunityPickRepository
import com.novelrealm.mobile.core.data.communitypick.linkChapter
import com.novelrealm.mobile.core.data.communitypick.linkNovel
import com.novelrealm.mobile.core.data.communitypick.readNovel
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedChapter
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedNovel
import com.novelrealm.mobile.core.ui.bookcard.displayNumber
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ShareBookViewModelTest {
    @get:Rule val main = MainDispatcherRule(StandardTestDispatcher())

    private val steps = mutableListOf<String>()
    private lateinit var novel: SelectedNovel
    private lateinit var third: SelectedChapter
    private var ready = true

    private suspend fun viewModel(): ShareBookViewModel {
        val fixture = DatabaseFixture.open()
        val tides = fixture.readNovel("Tides", 5, read = 3)

        novel = SelectedNovel(tides.novel.id, tides.novel.title, null, null)
        third = SelectedChapter(tides.chapter(3).id, "Waves", 3.0)

        val links = AwaitNovelLink(CommunityPickRepository(fixture.handler), { novelId ->
            steps += "link"

            if (ready) {
                fixture.linkNovel(novelId, 70)
                fixture.linkChapter(third.chapterId, 703)
            }
        }, { steps += "flush" }, budget = 1.seconds)

        return ShareBookViewModel(links, unusedApi())
    }

    @Test
    fun aChapterFlushesOnceAndUsesBothServerIdsEvenOnDoubleTap() = runTest {
        val model = viewModel()

        model.onAction(ShareBookAction.Link(novel, third))
        model.onAction(ShareBookAction.Link(novel, third))
        advanceUntilIdle()

        val state = model.uiState.value
        val card = state.card

        assertEquals(listOf("flush", "link"), steps)
        assertEquals(MessageKind.CHAPTER, state.chosen?.kind)
        assertEquals(listOf(70L, 703L), listOf(card?.novelId, card?.chapterId))
        assertEquals("Tides" to 3, card?.novelTitle to card?.chapterNumber)
        assertEquals("Waves", card?.chapterTitle)
        assertEquals(false, card?.chapterUnnumbered)
    }

    @Test
    fun theChapterCardKeepsItsFractionWhileTheMessageWaitsForDelivery() = runTest {
        val model = viewModel()

        model.onAction(ShareBookAction.Link(novel, third.copy(number = 3.5)))
        advanceUntilIdle()

        assertEquals(3.5, model.uiState.value.card?.displayNumber?.toDouble())
    }

    @Test
    fun retryAfterATimeoutSharesTheWholeBookWithoutItsLastChapter() = runTest {
        val model = viewModel()
        ready = false

        model.onAction(ShareBookAction.Link(novel, null))
        advanceUntilIdle()

        val failure = model.uiState.value
        ready = true
        model.onAction(ShareBookAction.Retry)
        advanceUntilIdle()

        val retried = model.uiState.value

        assertNull(failure.card)
        assertFalse(failure.linking)
        assertEquals(UiText.Resource(R.string.ui_community_link_pending), failure.error)
        assertEquals(listOf("flush", "link", "flush", "link"), steps)
        assertEquals(MessageKind.NOVEL, retried.chosen?.kind)
        assertEquals(70L, retried.card?.novelId)
        assertNull(retried.card?.chapterId)
        assertNull(retried.error)
    }

    @Test
    fun aQuoteLeavesWithTheCardThisPhoneHoldsBeforeTheServerHasIt() = runTest {
        val made = CardPrint(local = "sea.png")
        val cards = object : CardStore by unusedApi() {
            override fun card(quoteId: Long) = flowOf(made)
        }

        val model = ShareBookViewModel(AwaitNovelLink(CommunityPickRepository(DatabaseFixture.open().handler), {}, {}),
            cards)

        model.onAction(ShareBookAction.Quote(quote(17, 5, 703, "The sea withdrew.")))
        advanceUntilIdle()

        val chosen = model.uiState.value.chosen

        assertEquals(MessageKind.QUOTE, chosen?.kind)
        assertEquals(17L to 703L, chosen?.card?.quoteId to chosen?.card?.chapterId)
        assertEquals(made, chosen?.print)
    }

    @Test
    fun closingDuringLinkingDiscardsTheOutstandingSelection() = runTest {
        val model = viewModel()
        ready = false

        model.onAction(ShareBookAction.Link(novel, third))
        runCurrent()
        model.onAction(ShareBookAction.Close)
        advanceUntilIdle()

        assertEquals(ShareBookUiState(), model.uiState.value)
        assertEquals(listOf("flush", "link"), steps)
    }
}
