package com.novelrealm.mobile.feature.messages.sharing

import com.novelrealm.client.model.MessageKind
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.communitypick.PickChapter
import com.novelrealm.mobile.core.data.communitypick.PickNovel
import com.novelrealm.mobile.core.designsystem.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Test

private const val NOVEL_ID = 19L

class ShareRowsTest {
    private val book = ShareBook(NOVEL_ID, "Shadow Slave", null)
    private val dyke = PickChapter(3, "Chapitre 12.1 - La digue", number = 12.100000381469727)
    private val lighthouse = PickChapter(4, "Le phare", number = 12.5)
    private val prologue = PickChapter(1, "Prologue", number = null)

    private fun readLast(chapter: PickChapter) = recentReads(listOf(PickNovel(NOVEL_ID, "Shadow Slave", null, null,
        favorite = true, serverNovelId = null, lastRead = chapter)), MessageKind.CHAPTER).single()

    @Test
    fun aChapterToShareReadsAsInTheFeed() {
        val lines = chapterChoices(book, listOf(lighthouse, dyke, prologue), "").map { it.label }
        val number = UiText.Resource(R.string.common_chapter_number, listOf("12.5"))

        assertEquals(listOf(UiText.Resource(R.string.ui_chapter_title_label, listOf(number, "Le phare")),
            UiText.Raw("Chapitre 12.1 - La digue"), UiText.Raw("Prologue")), lines)
    }

    @Test
    fun aSearchFindsAChapterByItsDecimals() {
        val found = chapterChoices(book, listOf(lighthouse, dyke, prologue), "12.5")

        assertEquals(listOf(lighthouse.chapterId), found.map { it.book?.chapterId })
    }

    @Test
    fun theLastReadingNamesItsNumberOnlyWhenTheSiteGivesOne() {
        assertEquals(UiText.Resource(R.string.messages_share_recent_chapter, listOf("Shadow Slave", "12.1")),
            readLast(dyke).label)
        assertEquals(listOf(UiText.Raw("Shadow Slave"), UiText.Raw("Prologue")),
            readLast(prologue).let { listOf(it.label, it.detail) })
    }
}
