package com.novelrealm.mobile.core.data.cardprint.composition

import com.novelrealm.client.model.ChapterRefResponse
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.quotecard.CardLook
import com.novelrealm.mobile.core.data.quotecard.CardRange
import com.novelrealm.mobile.core.data.quotecard.CardSignature
import com.novelrealm.mobile.core.data.quotecard.CardTemplateId
import com.novelrealm.mobile.core.data.quotecard.QuoteCard
import com.novelrealm.mobile.core.designsystem.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val ORIGINAL = "La mer monte. Le phare s’allume."

internal val testWording = CardWording { it.printed() }

private fun UiText.printed(): String = when (this) {
    is UiText.Raw -> text
    is UiText.Resource -> (listOf(id) + args.map { if (it is UiText) it.printed() else it }).joinToString("|")
    is UiText.Plural -> error("Unexpected plural")
}

class CardWordsTest {
    private val wording = testWording
    private val chapter = wording.text(R.string.common_chapter_number, 1)
    private val passage = CardPassage(ORIGINAL, 7, "Les Marées d’Ardent", null, 1, "Le départ", "Iris Vey")
    private val card = QuoteCard(CardLook(CardTemplateId.VOILE))

    @Test
    fun anExcerptCutInsideASentenceIsMarkedWithEllipses() {
        assertEquals("[…] mer monte […]", wording.words(passage, card.copy(kept = CardRange(3, 12)), null).body)
        assertEquals("Le phare s’allume.", wording.words(passage, card.copy(kept = CardRange(14, 32)), null).body)
    }

    @Test
    fun aRewriteThatIsNotInThePassageIsCreditedAfterTheNovel() {
        val adapted = wording.words(passage, card.copy(rewrite = "La mer se lève."), null)

        assertEquals(wording.text(R.string.ui_card_adapted_label, passage.novel), adapted.title)
        assertEquals("Les Marées d’Ardent", wording.words(passage, card.copy(rewrite = "Le phare"), null).title)
    }

    @Test
    fun theSignatureAddsTheChapterTitleTheAuthorAndTheReader() {
        val signed = card.copy(signature = CardSignature(chapterTitle = true, author = true, reader = true))

        assertEquals(chapter, wording.words(passage, card, "Lou").details)
        assertEquals(listOf(wording.text(R.string.ui_chapter_title_label, chapter, "Le départ"), "Iris Vey",
            wording.text(R.string.ui_card_chosen_by_label, "Lou")).joinToString("\n"),
                wording.words(passage, signed, "Lou").details)
        assertEquals(
            "Chapitre 1 — Le départ",
            wording.words(passage.copy(chapterTitle = "Chapitre 1 — Le départ"), signed, null).details.lines().first(),
        )

        assertEquals(
            "Chapter 1 - 1: Nightmare Begins",
            wording.words(passage.copy(chapterTitle = "Chapter 1 - 1: Nightmare Begins"), signed, null).details.lines()
                .first(),
        )

        assertEquals(chapter, wording.words(passage.copy(chapterTitle = ""), signed, null).details.lines().first())
    }

    @Test
    fun aSavedQuotePrintsTheSourceNumberAndKeepsItsPositionForDrafts() {
        val ref = ChapterRefResponse("/chapter", 18, "3.50".toBigDecimal(), 2, "Interlude")
        val quote = QuoteResponse(null, 18, 2, ref, ref.title, "2026-12-20", 12, null, null, 7, null,
            passage.novel, null, ORIGINAL, false)
        val saved = bookRefJson.decodeFromString<CardPassage>(bookRefJson.encodeToString(CardPassage.from(quote)))
        val unnumbered = CardPassage.from(quote.copy(chapterRef = ref.copy(number = null)))
        val decimal = UiText.Resource(R.string.ui_chapter_decimal_label, listOf("3", "5"))

        assertEquals(2, saved.chapter)
        assertEquals(3.5, saved.messageShare(quote.id).chapterRef?.number?.toDouble())
        assertEquals(wording.text(R.string.common_chapter_number, decimal), wording.words(saved, card, null).details)
        assertEquals(wording.text(R.string.common_chapter_label), wording.words(unnumbered, card, null).details)
        assertEquals("Interlude", wording.words(unnumbered, card.copy(signature = CardSignature(chapterTitle = true)),
            null).details)
    }

    @Test
    fun theWholePassageShowsTheWordsLeftOutFaint() {
        val words = wording.words(passage, card.copy(kept = CardRange(14, 32)), null, whole = true)

        assertEquals(ORIGINAL, words.body)
        assertEquals(listOf(0 until 14), words.ghosts)
    }

    @Test
    fun anEmptyRewriteShowsThePlaceholderAndAPageCountsItself() {
        val empty = wording.words(passage, card.copy(rewrite = ""), null)

        assertTrue(empty.placeholder)
        assertEquals(wording.text(R.string.app_name), empty.wordmark)

        val page = wording.page(2, 3)

        assertEquals(listOf(chapter, page).joinToString("\n"), CardWords("abc", "t", chapter).page(1..2, page).details)
    }
}
