package com.novelrealm.mobile.core.data.extension.lnreader.source

import com.novelrealm.mobile.core.data.source.catalogue.ChapterTextException
import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

private const val PAGE = "https://lumiere.test/novel/1"

class PluginChapterTextTest {

    @Test
    fun aChapterOfAFewWordsIsReadAsItIs() {
        assertEquals("The end.", chapterTextOf("<div><p>The end.</p></div>", PAGE))
    }

    @Test
    fun aChapterGivenWithoutMarkupKeepsItsLines() {
        assertEquals("First line.\nIf a < b, leave.", chapterTextOf("First line.\nIf a < b, leave.\n", PAGE))
    }

    @Test
    fun aChapterOfImagesSaysSoAsTheOtherSourcesDo() {
        val images = """<p><img src="https://lumiere.test/1.jpg"><img src="https://lumiere.test/2.jpg"></p>"""

        assertThrows(ChapterTextException.ImagesOnly::class.java) { chapterTextOf(images, PAGE) }
    }

    @Test
    fun anAnswerWithNothingInItIsAPageThatChanged() {
        assertThrows(PageChangedException::class.java) { chapterTextOf("<div> </div>", PAGE) }
        assertThrows(PageChangedException::class.java) { chapterTextOf("", PAGE) }
    }
}
