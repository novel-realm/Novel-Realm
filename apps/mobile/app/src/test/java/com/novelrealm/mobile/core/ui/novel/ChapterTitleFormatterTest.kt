package com.novelrealm.mobile.core.ui.novel

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val CHAPTER_NUMBER = 7

/** 12.1 as the phone stores it: a source reads it as a Float, which its row widens to a Double. */
private const val STORED_12_1 = 12.100000381469727

class ChapterTitleFormatterTest {

    @Test
    fun chapterWithATitleShowsIt() {
        assertEquals(UiText.Raw("L'éveil"), chapterDisplayTitle("L'éveil", 7.0))
    }

    @Test
    fun chapterWithoutTitleShowsItsNumberWithItsDecimalsOnly() {
        val decimal = UiText.Resource(R.string.ui_chapter_decimal_label, listOf("12", "5"))

        assertEquals(UiText.Resource(R.string.common_chapter_number, listOf("7")), chapterDisplayTitle("", 7.0))
        assertEquals(UiText.Resource(R.string.common_chapter_number, listOf(decimal)), chapterDisplayTitle(" ", 12.5))
    }

    @Test
    fun aNumberShowsTheDecimalsOfItsSiteWithoutThoseOfItsStorage() {
        assertEquals("12", formatChapterNumber(12.0))
        assertEquals("12.5", formatChapterNumber(12.5))
        assertEquals("12.1", formatChapterNumber(STORED_12_1))
        assertEquals("1.4", formatChapterNumber(1.4f))
        assertEquals("0.5", formatChapterNumber(0.5))
    }

    @Test
    fun aChapterWithoutANumberShowsItsTitleAloneAndNeverAZero() {
        val decimal = UiText.Resource(R.string.ui_chapter_decimal_label, listOf("12", "1"))

        assertEquals(UiText.Raw("Prologue"), chapterLine("Prologue", null))
        assertEquals(UiText.Raw("Prologue"), chapterLine("Prologue", -1.0, short = true))
        assertEquals(UiText.Raw("Prologue"), chapterReference("Prologue", null))
        assertEquals(UiText.Resource(R.string.common_chapter_label), chapterLine("", null))
        assertEquals(UiText.Resource(R.string.common_chapter_label), chapterDisplayTitle("", -1.0))
        assertEquals(UiText.Resource(R.string.common_chapter_number_short, listOf(decimal)),
            chapterReference("La digue", STORED_12_1))
    }

    @Test
    fun aTitleNamesItsNumberInFrenchOrEnglish() {
        assertTrue(titleNamesNumber("Chapitre 12", 12))
        assertTrue(titleNamesNumber("Chapitre 1 — La marée 1", 1))
        assertTrue(titleNamesNumber("Chapter 1 - 1: Nightmare Begins", 1))
        assertTrue(titleNamesNumber("Chapter 355 : The Ball (4)", 355))
        assertTrue(titleNamesNumber("Chapter 94 94 – Favor", 94))
        assertTrue(titleNamesNumber("Ch. 12", 12))
        assertTrue(titleNamesNumber("12. L'éveil", 12))
        assertTrue(titleNamesNumber("Chapitre 007", 7))
        assertTrue(titleNamesNumber("Chapter 12.5 - Nightmare", 12.5))
        assertTrue(titleNamesNumber("Chapitre 12,10 - La digue", STORED_12_1))
        assertTrue(titleNamesNumber("12,5. Le phare", 12.5))
    }

    @Test
    fun aTitleThatNamesAnotherNumberOrNoneDoesNot() {
        assertFalse(titleNamesNumber("Chapter 67: Bizarre (2)", 68))
        assertFalse(titleNamesNumber("Chapter 120", 12))
        assertFalse(titleNamesNumber("Chapter 12.5", 12))
        assertFalse(titleNamesNumber("Chapter 12.5", 1))
        assertFalse(titleNamesNumber("Chapter chapter 124", 124))
        assertFalse(titleNamesNumber("L'éveil du 12", 12))
        assertFalse(titleNamesNumber("Review chapter", 1))
        assertFalse(titleNamesNumber("10,000 Years Later", 10))
    }

    @Test
    fun attachmentsShowASingleLocalizedNumberAndKeepNumbersBelongingToTheTitle() {
        val label = UiText.Resource(R.string.common_chapter_number_short, listOf("7"))

        assertEquals(UiText.Resource(R.string.ui_attachment_chapter_label, listOf(label, "Slave Caravan")),
            attachmentChapterLine("Chapter 7 - 7: Slave Caravan", CHAPTER_NUMBER))
        assertEquals(UiText.Resource(R.string.ui_attachment_chapter_label, listOf(label, "Room 7")),
            attachmentChapterLine("Room 7", CHAPTER_NUMBER))
        assertEquals(label, attachmentChapterLine("Chapitre 7", CHAPTER_NUMBER))
        assertEquals(UiText.Raw("Preface"), attachmentChapterLine("Preface", null))
    }

    @Test
    fun attachmentsDropRepeatedNumbersWithDifferentSeparatorsOnlyWhenTheyMatch() {
        val label = UiText.Resource(R.string.common_chapter_number_short, listOf("42"))
        val expected = attachmentChapterLine("Sum of its Parts", 42)

        assertEquals(expected, attachmentChapterLine("Chapter 42 - 42. Sum of its Parts", 42))
        assertEquals(UiText.Resource(R.string.ui_attachment_chapter_label, listOf(label, "42 Wonders")),
            attachmentChapterLine("Chapter 42 - 42 Wonders", 42))
        assertEquals(expected, attachmentChapterLine("42: Ch. 42 — Sum of its Parts", 42))
        assertEquals(attachmentChapterLine("42.5 Miles", 42), attachmentChapterLine("Chapter 42 - 42.5 Miles", 42))
        assertEquals(attachmentChapterLine("420 Miles", 42), attachmentChapterLine("Chapter 42 - 420 Miles", 42))
    }

    @Test
    fun theChapterLineShowsTheNumberOnce() {
        assertEquals(UiText.Resource(R.string.common_chapter_number, listOf("7")), chapterLine(" ", CHAPTER_NUMBER))
        assertEquals(
            UiText.Resource(R.string.ui_chapter_title_label,
                listOf(UiText.Resource(R.string.common_chapter_number, listOf("7")), "L'éveil")),
                    chapterLine("L'éveil", CHAPTER_NUMBER))
        assertEquals(UiText.Raw("Chapter 7 - 7: Slave Caravan"),
            chapterLine("Chapter 7 - 7: Slave Caravan", CHAPTER_NUMBER))
        assertEquals(
            UiText.Resource(R.string.ui_chapter_title_label,
                listOf(UiText.Resource(R.string.common_chapter_number, listOf("7")), "Chapter 6: Journey (1)")),
                    chapterLine("Chapter 6: Journey (1)", CHAPTER_NUMBER))
    }
}
