package com.novelrealm.mobile.core.data.passage

import com.novelrealm.client.model.ChapterRefResponse
import com.novelrealm.client.model.PostBookResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.cardprint.composition.testWording
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.data.quotecard.CardLook
import com.novelrealm.mobile.core.data.quotecard.CardTemplateId
import com.novelrealm.mobile.core.data.quotecard.QuoteCard
import com.novelrealm.mobile.core.designsystem.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardPassageTest {
    private val ref = ChapterRefResponse("part", 10534, "374.5".toBigDecimal(), 377, "An interlude")
    private val post = socialPost(19, kind = SocialPostKind.QUOTE, text = "Caption")
    private val book = PostBookResponse(author = null, chapterId = ref.chapterId, chapterNumber = ref.ordinal,
        chapterTitle = ref.title, coverImageUrl = null, novelId = 9, title = "A book",
        chapterRef = ref, novelRef = null)
    private val quote = post.copy(content = post.content?.copy(quotedText = "The sea rises.", quoteId = 7), book = book)
    private val wording = testWording
    private val design = QuoteCard(CardLook(CardTemplateId.VOILE))

    @Test
    fun theCardPrintsTheSourceNumberAndKeepsThePositionForItsSavedDesign() {
        val passage = requireNotNull(CardPassage.from(quote))

        val decimal = UiText.Resource(R.string.ui_chapter_decimal_label, listOf("374", "5"))

        assertEquals(377, passage.chapter)
        assertEquals(wording.text(R.string.common_chapter_number, decimal),
            wording.words(passage, design, null).details)
    }

    @Test
    fun theCaptionAndProfileCreditUseTheSameLocalizedDecimalAsThePrint() {
        val passage = requireNotNull(CardPassage.from(quote))
        val digits = UiText.Resource(R.string.ui_chapter_decimal_label, listOf("374", "5"))

        assertEquals(UiText.Resource(R.string.ui_card_reference_label, listOf(passage.novel, digits)),
            passage.reference)
        assertEquals(UiText.Raw(passage.novel), passage.copy(sourceNumber = null).reference)
    }

    @Test
    fun sendingThePublishedQuoteKeepsTheChapterLocator() {
        val passage = requireNotNull(CardPassage.from(quote))

        val sent = passage.messageShare(7)

        assertEquals(ref, sent.chapterRef)
        assertEquals(passage, CardSource.of(sent)?.passage)
        assertNull(CardSource.of(sent.copy(spoilerHidden = true)))
    }

    @Test
    fun sharingFromTheReaderKeepsTheSourceNumberEvenBeforeThereIsALocator() {
        val passage = CardPassage("Words", 1, "Tides", null, 377, "Interlude", sourceNumber = 374.5)

        assertEquals(passage, CardSource.of(passage.messageShare(7))?.passage)
    }

    @Test
    fun aChapterWithoutANumberDoesNotPrintItsPosition() {
        val unnamed = book.copy(chapterRef = null, chapterUnnumbered = true)
        val passage = requireNotNull(CardPassage.from(quote.copy(book = unnamed)))

        assertEquals(wording.text(R.string.common_chapter_label), wording.words(passage, design, null).details)
    }
}
