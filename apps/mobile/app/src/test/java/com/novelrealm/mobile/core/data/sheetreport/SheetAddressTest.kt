package com.novelrealm.mobile.core.data.sheetreport

import com.novelrealm.client.model.ReportedChapterResponse
import com.novelrealm.client.model.SheetReportResponse
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.database.networkChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val EXTENSION = "lnreader:alpha"

private fun listed(vararg urls: String): List<Chapter> = urls.mapIndexed { index, url ->
    networkChapter(novelId = 1, index = index).copy(id = index.toLong(), url = url, sourceOrder = index.toLong())
}

class SheetAddressTest {

    @Test
    fun anAddressOfASiteIsNamedWithoutTheSchemeAndHostTheServerStrips() {
        fun ofSite(url: String) = addressOf("alpha", url)

        assertEquals("/", ofSite("HTTPS://alpha.example.org"))
        assertEquals("/c/1?page=2", ofSite("http://alpha.example.org/c/1?page=2"))
        assertEquals("alpha://c/1", ofSite("alpha://c/1"))
        assertEquals("/c/1", ofSite("//alpha.example.org/c/1"))
        assertEquals("/?c=1", ofSite("https://alpha.example.org?c=1"))
    }

    @Test
    fun anAddressOfAnExtensionGoesAsTheExtensionGivesIt() {
        val given = listOf("https://alpha.example.org/fiction/1", "fiction/1", "http://192.168.1.4:8080/b?id=3", "{7}")

        assertEquals(given, given.map { addressOf(EXTENSION, it) })
    }

    @Test
    fun theChaptersOfAnExtensionAreFoundInTheAnswerByTheAddressItGaveThem() {
        val answer = SheetReportResponse(1,
            listOf(ReportedChapterResponse("https://alpha.example.org/c/1", 1, 100, null)), true, 30, 12)

        val sheet = listOf(answer).reportedSheet(EXTENSION)

        assertEquals(100L to 1, sheet.chapterIdOf("https://alpha.example.org/c/1") to
            sheet.numberOf("https://alpha.example.org/c/1"))
        assertNull(sheet.chapterIdOf("/c/1"))
    }

    @Test
    fun aChapterOfAnExtensionWithoutAnAddressTheServerKeepsIsLeftOutForGood() {
        val rows = listed("c/3", " ", "c\n2", "c".repeat(513), "c/1")

        assertEquals(listOf("c/3", "c/1"), chaptersToReport(EXTENSION, rows, linked = emptySet()).map { it.url })
        assertEquals(listOf("c/3"), chaptersToReport(EXTENSION, rows, linked = setOf(4)).map { it.url })
    }
}
