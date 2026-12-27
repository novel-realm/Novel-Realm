package com.novelrealm.mobile.core.ui.bookcard

import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.PostBookResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.catalog.chapterRefResponse
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Test

class HeadingBookTest {
    @Test
    fun aChapterShowsItsNumberAndTitle() {
        val line = book(chapterNumber = 12, chapterTitle = "L'éveil").heading(null).chapter

        assertEquals(
            UiText.Resource(R.string.ui_attachment_chapter_label,
                listOf(UiText.Resource(R.string.common_chapter_number, listOf("12")), "L'éveil")), line)
    }

    @Test
    fun aVeiledChapterWithoutTitleShowsItsNumberAlone() {
        val line = book(chapterNumber = 40, chapterTitle = null).heading(NrVeilReason.Beyond).chapter

        assertEquals(UiText.Resource(R.string.common_chapter_number, listOf("40")), line)
    }

    @Test
    fun aVeiledChapterShowsTheNumberOfItsSourceRatherThanItsPlace() {
        val veiled = book(chapterNumber = 377).copy(chapterSourceNumber = "374.5".toBigDecimal())
        val decimal = UiText.Resource(R.string.ui_chapter_decimal_label, listOf("374", "5"))

        assertEquals(UiText.Resource(R.string.common_chapter_number, listOf(decimal)),
            veiled.heading(NrVeilReason.Beyond).chapter)
    }

    @Test
    fun aChapterItsSiteDoesNotNumberIsUnreadWhileVeiledThenShowsItsTitle() {
        val interlude = book(chapterNumber = 4).copy(chapterUnnumbered = true)

        assertEquals(UiText.Resource(R.string.ui_chapter_unread_label), interlude.heading(NrVeilReason.Beyond).chapter)
        assertEquals(UiText.Raw("The gulls"), interlude.copy(chapterTitle = "The gulls").heading(null).chapter)
    }

    @Test
    fun theWholeNovelShowsItsAuthor() {
        assertEquals("Guiltythree", book(author = "Guiltythree").heading(null).author)
    }

    @Test
    fun theWholeNovelWithoutAuthorKeepsTheWholeNovelSelection() {
        assertEquals(UiText.Resource(R.string.ui_chapter_whole_novel_label), book().heading(null).selection)
    }

    @Test
    fun aMarkHidesTheTitleEvenWhenTheServerSentItButTheStarsStay() {
        val chapter = book(118, "The return").heading(NrVeilReason.Marked)
        val review = book().heading(NrVeilReason.Marked, rating = 4)

        assertEquals(UiText.Resource(R.string.common_chapter_number, listOf("118")), chapter.chapter)
        assertNull(review.chapter)
        assertEquals(4, review.rating)
    }

    @Test
    fun aSitePrefixIsLocalizedWithoutDoublingTheNumber() {
        val book = book(3, "Chapter 3 - Journal de Jonathan Harker").heading(null)

        assertEquals(UiText.Resource(R.string.ui_attachment_chapter_label, listOf(
            UiText.Resource(R.string.common_chapter_number, listOf("3")), "Journal de Jonathan Harker")), book.chapter)
    }

    @Test
    fun theQuoteDrawerFallsBackToTheSavedPositionOnlyWhenTheLocatorIsMissing() {
        val ref = chapterRefResponse(21, ordinal = 2).copy(number = "3.5".toBigDecimal())

        assertEquals(ref.number, displayChapterNumber(ref, 2))
        assertNull(displayChapterNumber(ref.copy(number = null), 2))
        assertEquals(2, displayChapterNumber(null, 2))
    }

    @Test
    fun messageAndPostKeepTheSitesDecimalNumberBehindTheVeilAndHideAnUnnumberedTitle() {
        val ref = chapterRefResponse(6, 12, "The cave").copy(number = "11.5".toBigDecimal())
        val share = MessageShareResponse(null, 6, 12, ref, null, 5, null, "Wind", null, null, true, false)
        val post = book(12).copy(chapterRef = ref)
        val decimal = UiText.Resource(R.string.ui_chapter_decimal_label, listOf("11", "5"))
        val number = UiText.Resource(R.string.common_chapter_number, listOf(decimal))

        assertEquals(number, share.heading(NrVeilReason.Marked).chapter)
        assertEquals(number, post.heading(NrVeilReason.Beyond).chapter)
        assertEquals(UiText.Resource(R.string.ui_attachment_chapter_label, listOf(number, "The cave")),
            share.heading(null).chapter)
        assertEquals(UiText.Resource(R.string.ui_chapter_unread_label),
            share.copy(chapterRef = ref.copy(number = null)).heading(NrVeilReason.Marked).chapter)
    }

    @Test
    fun messageHeadingsUseTheSnapshotAndHideTheChapterTitleBehindEitherVeil() {
        val share = MessageShareResponse(null, 6, 12, null, null, 5, null, "Wind", null, null, true, false,
            novelAuthor = "S. Fox", chapterTitle = "The cave")
        val chapter = UiText.Resource(R.string.common_chapter_number, listOf("12"))

        assertEquals("S. Fox", share.heading(null).author)
        assertEquals(UiText.Resource(R.string.ui_attachment_chapter_label, listOf(chapter, "The cave")),
            share.heading(null).chapter)
        assertEquals(chapter, share.heading(NrVeilReason.Beyond).chapter)
        assertEquals(chapter, share.heading(NrVeilReason.Marked).chapter)
        assertEquals(UiText.Resource(R.string.ui_chapter_unread_label),
            share.copy(chapterUnnumbered = true).heading(NrVeilReason.Marked).chapter)
    }

    private fun book(chapterNumber: Int? = null, chapterTitle: String? = null, author: String? = null) =
        PostBookResponse(novelId = 1, title = "Shadow Slave", coverImageUrl = null, chapterId = chapterNumber?.toLong(),
            chapterNumber = chapterNumber, chapterTitle = chapterTitle, author = author, chapterRef = null,
            novelRef = null)
}
