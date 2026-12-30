package com.novelrealm.mobile.app.navigation.card

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.app.sendto.Sending
import com.novelrealm.mobile.app.shell.ShellRoute
import com.novelrealm.mobile.core.data.card.shown.CardOrigin
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.ui.backstack.EntryHandles
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.feature.card.CardRoute
import com.novelrealm.mobile.feature.forge.editor.ForgeRoute
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class CardNavigationTest {
    @get:Rule val compose = createComposeRule()

    private val api = FakeQuoteApi()
    private val sending = Sending()
    private val quotes = QuoteRepository(api)
    private val stack = RouteStack(mutableListOf<NavKey>(ShellRoute), EntryHandles())
    private val passage = CardPassage("The sea.", 3, "Dracula", null, 9, "The letter")
    private val card = CardSource(passage, quoteId = 5, postId = 8)
    private val first = card.copy(quoteId = 4)
    private val last = card.copy(quoteId = 6)
    private val editor = ForgeRoute.from(card)
    private var shown by mutableStateOf(true)

    @Test
    fun backSkipsTheDeletedCardAndItsEditorWithoutRecreatingThePostAboveThem() {
        follow(gallery(card), editor)

        val opened = stack.places.last()

        delete(5)
        assertEquals(opened, stack.places.last())

        stack.pop()
        assertEquals(ShellRoute, stack.top)
    }

    @Test
    fun theGalleryKeepsTheCardSwipedToAndThenMovesToItsNeighbour() {
        follow(gallery(first, card, last), editor)
        stack.handleOf(1)[CARD_PAGE] = 2

        delete(4)
        assertEquals(gallery(card, last).copy(index = 1), stack.places[1].route)
        assertEquals(editor, stack.places[2].route)

        stack.handleOf(1)[CARD_PAGE] = 0
        delete(5)
        stack.pop()
        assertEquals(gallery(last), stack.top)
    }

    @Test
    fun deletingTheLastCardWhileItIsOpenReturnsToThePreviousOne() {
        follow(gallery(first, card).copy(index = 1))
        stack.pop()

        delete(5)
        assertEquals(gallery(first), stack.top)

        delete(4)
        assertEquals(ShellRoute, stack.top)
    }

    @Test
    fun aFailedDeletionLeavesTheCardAndEditorOpen() {
        val original = gallery(card)
        follow(original, editor)
        api.onDelete = { throw IOException("offline") }

        delete(5)
        stack.pop()
        assertEquals(editor, stack.top)

        stack.pop()
        assertEquals(original, stack.top)
    }

    @Test
    fun aCardDeletedWhileTheScreenIsMadeAgainClosesOnceItIsBack() {
        follow(gallery(card), editor)

        show(panel = false)
        delete(5)
        show(panel = true)

        stack.pop()
        assertEquals(ShellRoute, stack.top)
    }

    @Test
    fun onlyRemovingTheQuoteBeingSharedClosesTheSheet() {
        follow()
        sending.share(card)

        delete(4)
        assertEquals(card.quoteId, sending.quoteId)

        sending.choose(null)
        show(panel = false)
        delete(5)
        show(panel = true)
        assertNull(sending.pending)
    }

    private fun follow(vararg routes: NavKey) {
        val model = DeletedCardsViewModel(quotes)
        routes.forEach(stack::push)
        stack.push(PostRoute(8))
        compose.setContent { if (shown) stack.DeletedCardsPanel(sending, model) }
        compose.waitForIdle()
    }

    private fun show(panel: Boolean) {
        shown = panel
        compose.waitForIdle()
    }

    private fun delete(quote: Long) {
        runBlocking { quotes.delete(quote) }
        compose.waitForIdle()
    }

    private fun gallery(vararg cards: CardSource) =
        CardRoute.of(cards.map { ShownCard(it, CardOrigin.Quote(checkNotNull(it.quoteId))) })
}
