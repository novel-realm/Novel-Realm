package com.novelrealm.mobile.feature.novel.chapters

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.preference.chapter.ChapterSettings
import org.junit.Assert.assertEquals
import org.junit.Test

private const val NOVEL_ID = 7L

/** 12.1 as the phone stores it: a source reads it as a Float, which its row widens to a Double. */
private const val STORED_12_1 = 12.100000381469727

class ChapterRowTest {
    private val named = networkNovel()
    private val numbered = named.copy(chapterFlags = ChapterSettings.CHAPTER_DISPLAY_NUMBER)
    private val chapter = networkChapter(NOVEL_ID, 1).copy(name = "La digue", chapterNumber = STORED_12_1)
    private val decimal = UiText.Resource(R.string.ui_chapter_decimal_label, listOf("12", "1"))
    private val number = UiText.Resource(R.string.common_chapter_number, listOf(decimal))

    @Test
    fun aListByNumberShowsTheNumberOfTheSite() {
        assertEquals(UiText.Raw("La digue"), named.chapterTitle(chapter))
        assertEquals(number, numbered.chapterTitle(chapter))
        assertEquals(number, named.chapterTitle(chapter.copy(name = "")))
    }

    @Test
    fun aListByNumberNamesAChapterWithoutANumberByItsTitle() {
        val prologue = chapter.copy(name = "Prologue", chapterNumber = -1.0)

        assertEquals(UiText.Raw("Prologue"), numbered.chapterTitle(prologue))
    }
}
