package com.novelrealm.mobile.app.sendto

import androidx.compose.runtime.saveable.SaverScope
import com.novelrealm.client.model.ChapterRefResponse
import com.novelrealm.client.model.PostBookResponse
import com.novelrealm.mobile.core.data.cardprint.thumbnail.printRequest
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.data.quotecard.CardLook
import com.novelrealm.mobile.core.data.quotecard.CardRatio
import com.novelrealm.mobile.core.data.quotecard.CardTemplateId
import com.novelrealm.mobile.core.data.quotecard.QuoteCard
import com.novelrealm.mobile.core.ui.sendto.Recipient
import com.novelrealm.mobile.core.ui.sendto.SendItem
import com.novelrealm.mobile.core.ui.sendto.SendStart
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
    fun thePostAndTheFullSizePrintKeepTheSavedDesignAndPhoto() {
        val design = QuoteCard(CardLook(CardTemplateId.LUEUR), rewrite = "Rewritten")
        val styled = source.copy(design = design, photoUrl = "/photo", cardUpdatedAt = "2026-12-21T08:00:00Z")

        sending.share(styled)

        val draft = requireNotNull(restore().request?.quote())
        assertEquals(DraftCard(17, styled), draft)
        assertEquals(styled.printRequest("Mira", 0), draft.source.printRequest("Mira", 0))
    }

    @Test
    fun onlyThePreviewFromTheQuoteSheetPrintsInASquare() {
        sending.share(source)
        sending.choose(Recipient(9, "Kaito", null))

        val request = requireNotNull(restore().request)
        val preview = source.printRequest("Mira", 800, request.previewRatio)

        assertEquals(CardRatio.SQUARE.key, preview.format)
        assertNull(source.printRequest("Mira", 800).format)

        sending.send(request.item)
        assertNull(sending.request?.previewRatio)
    }

    @Test
    fun anExportCanFinishOnceAndCannotReplaceANewerShare() {
        val card = DraftCard(17, passage)
        sending.share(source)

        val request = requireNotNull(sending.request)
        sending.export(request)

        val restored = restore()
        assertEquals("The sheet waits for the other app", request, restored.request)

        val pending = requireNotNull(restored.printing)
        assertEquals(card, pending)
        assertTrue(restored.finish(pending))
        assertFalse(restored.finish(pending))
        assertNull(restored.printing)
        assertEquals("The sheet stays until the other app covers it", request, restored.request)

        sending.share(source.copy(quoteId = 18))

        assertFalse(sending.finish(card))
        assertEquals(18L, sending.request?.quote()?.quoteId)
    }

    private fun restore(): Sending {
        val saved = with(SendingSaver) { SaverScope { true }.save(sending) }

        return requireNotNull(SendingSaver.restore(requireNotNull(saved)))
    }
}
