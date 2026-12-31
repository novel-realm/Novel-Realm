package com.novelrealm.mobile.app.sendto

import androidx.compose.runtime.saveable.SaverScope
import com.novelrealm.client.model.ChapterRefResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.PostBookResponse
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.data.card.shown.CardAuthor
import com.novelrealm.mobile.core.data.card.shown.CardOrigin
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import com.novelrealm.mobile.core.ui.sendto.Recipient
import com.novelrealm.mobile.core.data.sendto.SendItem
import com.novelrealm.mobile.core.data.sendto.SendStart
import com.novelrealm.mobile.feature.messages.sendto.draft
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SendToLayerTest {
    private val passage = CardPassage("Verse one\nVerse two", 5, "Dracula", "/cover", 3, "The castle")
    private val source = CardSource(passage, quoteId = 17)
    private val sending = Sending()

    @Test
    fun savingAnOpenSheetPreservesTheChapterLocatorInsideThePost() {
        val ref = ChapterRefResponse("/three", 42, "3.5".toBigDecimal(), 4, "Interlude")
        val book = PostBookResponse("Stoker", 42, 4, ref, "Interlude", coverImageUrl = null, novelId = 5,
            novelRef = null, title = "Dracula")
        val item = SendItem.post(socialPost(1, text = "Read this").copy(book = book))

        sending.send(item)

        assertEquals(item, restore().request?.item)
        assertEquals(SendStart.Grid, sending.request?.start)
    }

    @Test
    fun theChoiceAndThePersonKeepTheWholeQuoteUntilDismissal() {
        sending.share(source)

        val open = restore()
        assertEquals(SendStart.Destinations(), open.request?.start)
        assertEquals(DraftCard(17, passage), open.request?.quote())

        val first = Recipient(9, "Kaito", null, 7)
        sending.choose(first)
        sending.choose(null)

        assertEquals(SendStart.Pick(first), restore().request?.start)
        assertEquals(SendItem.Share(passage.messageShare(17)), restore().request?.item)

        sending.close()
        assertNull(sending.request)
    }

    @Test
    fun searchStartsWithoutAPersonAndTheNextShareStartsOver() {
        sending.share(source)
        sending.choose(null)

        assertEquals(SendStart.Search, restore().request?.start)

        sending.close()
        sending.share(source)

        assertEquals(SendStart.Destinations(), sending.request?.start)
    }

    @Test
    fun aPublishedQuoteKeepsItsPostWhileTheSheetIsOpen() {
        sending.share(source.copy(postId = 31))

        assertEquals(SendStart.Destinations(postId = 31), restore().request?.start)
    }

    @Test
    fun aPublishedOrSentQuoteKeepsThePictureItWasSharedWith() {
        val print = CardPrint(local = "sea.png", height = 1080)
        val shared = source.copy(print = print)

        sending.share(shared)

        val request = requireNotNull(restore().request)
        assertEquals(print, request.quote()?.print)
        assertEquals(print, (request.item as SendItem.Share).print)
    }

    @Test
    fun aPublishedCardSendsOnlyThePictureEvenAfterTheSourceQuoteIsGone() {
        val author = CardAuthor(2, "Kaito", null)

        for (quote in listOf(17L, null)) {
            val card = source.copy(quoteId = quote, postId = 31, print = CardPrint(id = 81))
            sending.share(ShownCard(card, CardOrigin.Post(31), author))

            val request = requireNotNull(restore().request)
            val sent = request.item.draft().request(UUID.randomUUID())
            assertEquals(SendStart.Destinations(postId = 31), request.start)
            assertNull(request.quote())
            assertEquals(card, request.item.picture)
            assertEquals(MessageKind.QUOTE, sent.kind)
            assertEquals(31L, sent.quotePostId)
            assertNull(sent.objectId)
            assertNull(sent.printId)
        }
    }

    @Test
    fun aReceivedCardAndAnOrphanedPrintOfferFriendsAndExportWithoutPublication() {
        val author = CardAuthor(2, "Kaito", null)
        val printed = source.copy(print = CardPrint(id = 81, imageUrl = "/card"), spoiler = true)
        val origin = CardOrigin.Message(4, 7)

        for (card in listOf(ShownCard(printed, origin, author), ShownCard(printed.copy(quoteId = null), origin))) {
            sending.share(card)

            val request = requireNotNull(restore().request)
            assertEquals(SendStart.Destinations(), request.start)
            assertNull(request.quote())
            assertNull(sending.quoteId)
            assertNull(sending.printing)
            assertEquals(card.source, request.item.picture)

            sending.choose(null)

            val search = requireNotNull(restore().request)
            val sent = search.item.draft().request(UUID.randomUUID())
            assertEquals(SendStart.Search, search.start)
            assertEquals(MessageKind.QUOTE, sent.kind)
            assertNull(sent.objectId)
            assertNull(sent.printId)
            assertNull(sent.quotePostId)
            assertEquals(7L, sent.quoteMessageId)

            sending.export(request)

            assertEquals(card.source, restore().printing)
        }
    }

    @Test
    fun onesOwnCardInAMessageLeavesAsTheirQuote() {
        sending.share(ShownCard(source, CardOrigin.Message(4, 7)))

        assertEquals(SendItem.quote(source), sending.request?.item)
    }

    @Test
    fun anExportCanFinishOnceAndCannotReplaceANewerShare() {
        sending.share(source)

        val request = requireNotNull(sending.request)
        sending.export(request)

        val restored = restore()
        assertEquals("The sheet waits for the other app", request, restored.request)

        val pending = requireNotNull(restored.printing)
        assertEquals(source, pending)
        assertTrue(restored.finish(pending))
        assertFalse(restored.finish(pending))
        assertNull(restored.printing)
        assertEquals("The sheet stays until the other app covers it", request, restored.request)

        sending.share(source.copy(quoteId = 18))

        assertFalse(sending.finish(source))
        assertEquals(18L, sending.request?.quote()?.quoteId)
    }

    private fun restore(): Sending {
        val saved = with(SendingSaver) { SaverScope { true }.save(sending) }

        return requireNotNull(SendingSaver.restore(requireNotNull(saved)))
    }
}
