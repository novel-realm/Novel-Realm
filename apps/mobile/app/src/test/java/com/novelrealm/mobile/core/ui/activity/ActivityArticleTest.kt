package com.novelrealm.mobile.core.ui.activity

import com.novelrealm.client.model.PostBookResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityArticleTest {
    @Test
    fun aChapterShowsItsNumberAndTitle() {
        val line = bookCardLine(book(chapterNumber = 12, chapterTitle = "L'éveil"))

        assertEquals(
            UiText.Resource(R.string.ui_chapter_title_label,
                listOf(UiText.Resource(R.string.common_chapter_number, listOf("12")), "L'éveil")), line)
    }

    @Test
    fun aVeiledChapterWithoutTitleShowsItsNumberAlone() {
        val line = bookCardLine(book(chapterNumber = 40, chapterTitle = null), veiled = true)

        assertEquals(UiText.Resource(R.string.common_chapter_number, listOf("40")), line)
    }

    @Test
    fun aChapterItsSiteDoesNotNumberIsUnreadWhileVeiledThenShowsItsTitle() {
        val interlude = book(chapterNumber = 4).copy(chapterUnnumbered = true)

        assertEquals(UiText.Resource(R.string.ui_chapter_unread_label), bookCardLine(interlude, veiled = true))
        assertEquals(UiText.Raw("The gulls"), bookCardLine(interlude.copy(chapterTitle = "The gulls")))
    }

    @Test
    fun theWholeNovelShowsItsAuthor() {
        assertEquals(UiText.Raw("Guiltythree"), bookCardLine(book(author = "Guiltythree")))
    }

    @Test
    fun theWholeNovelWithoutAuthorShowsRoman() {
        assertEquals(UiText.Resource(R.string.common_novel_label), bookCardLine(book()))
    }

    private fun book(chapterNumber: Int? = null, chapterTitle: String? = null, author: String? = null) =
        PostBookResponse(novelId = 1, title = "Shadow Slave", coverImageUrl = null, chapterId = chapterNumber?.toLong(),
            chapterNumber = chapterNumber, chapterTitle = chapterTitle, author = author, chapterRef = null,
            novelRef = null)
}
