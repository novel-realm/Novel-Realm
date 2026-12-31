package com.novelrealm.mobile.core.data.chapterlookup

import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.core.preference.chapter.ChapterSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterFilterTest {
    @Test
    fun alphabeticalOrderComparesTheTitlesWithoutTheirChapterNumbers() {
        val novel = networkNovel().copy(chapterFlags = ChapterSettings.CHAPTER_SORTING_ALPHABET)
        val last = networkChapter(1, 1).copy(name = "Chapter 1 - Winter")
        val first = networkChapter(1, 10).copy(name = "Chapter 10 - 10. Autumn")
        val middle = networkChapter(1, 2).copy(name = "Chapitre 2 : Summer")
        val chapters = listOf(last, first, middle)

        assertEquals(listOf(first, middle, last), chapters.sortedWith(getChapterSort(novel, false)))
        assertEquals(listOf(last, middle, first), chapters.sortedWith(getChapterSort(novel, true)))
    }
}
