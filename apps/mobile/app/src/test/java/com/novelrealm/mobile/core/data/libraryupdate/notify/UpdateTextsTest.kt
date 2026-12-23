package com.novelrealm.mobile.core.data.libraryupdate.notify

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.novellookup.toChapter
import com.novelrealm.mobile.core.designsystem.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Test

private const val NOVEL_ID = 7L

class UpdateTextsTest {

    /** The chapters of a site as the phone stores them, their numbers read as the sources read them. */
    private fun chapters(vararg numbers: Float) = numbers.mapIndexed { index, number ->
        SChapter(url = "/$index", name = "", chapterNumber = number).toChapter(NOVEL_ID, sourceOrder = index.toLong())
    }

    @Test
    fun theNewChaptersAreNamedByTheNumbersOfTheirSite() {
        assertEquals(UiText.Resource(R.string.notification_library_chapters_multiple_message, listOf("12.1, 13, 13.2")),
            chaptersDescription(chapters(13.2f, 13f, 12.1f)))
        assertEquals(UiText.Resource(R.string.notification_library_chapter_single_message, listOf("12.1")),
            chaptersDescription(chapters(12.1f)))
    }

    @Test
    fun aNewChapterWithoutANumberIsOnlyCounted() {
        assertEquals(UiText.Resource(R.string.notification_library_chapter_single_and_more_message, listOf("12.5", 1)),
            chaptersDescription(chapters(12.5f, -1f)))
        assertEquals(UiText.Plural(R.plurals.notification_library_chapters_generic_message, 1),
            chaptersDescription(chapters(-1f)))
    }
}
