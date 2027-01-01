package com.novelrealm.mobile.core.data.extension.lnreader.source

import com.novelrealm.mobile.core.data.extension.engine.ExtensionException
import com.novelrealm.mobile.core.data.extension.lnreader.program.ProgramException
import com.novelrealm.mobile.core.data.source.catalogue.ChapterTextException
import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.data.source.http.HttpException
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.sitenetwork.sites.BrowserCheckException
import java.io.IOException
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

    @Test
    fun aChapterWithAPadlockIsLockedWhenItsSiteAnswersWithoutTheText() {
        val silent = listOf(PageChangedException(PAGE, "the text"), HttpException(403, PAGE), words("Unlock it first"))

        assertEquals(List(3) { true }, silent.map { failureOf("🔒 Chapter 2", it) is ChapterTextException.Locked })
        assertEquals(silent, silent.map { failureOf("Chapter 2", it) })
    }

    @Test
    fun aSiteOutOfReachOrItsCheckIsToldEvenOfAChapterWithAPadlock() {
        val others = listOf(IOException("Offline"), HttpException(503, PAGE), BrowserCheckException(PAGE),
            ExtensionException("The extension did not answer in time"))

        assertEquals(others, others.map { failureOf("🔒 Chapter 2", it) })
    }

    private fun words(message: String) = ExtensionException(message, ProgramException(message, raised = false))

    private fun failureOf(name: String, error: Exception) = chapterFailure(SChapter("/novel/1", name), PAGE, error)
}
