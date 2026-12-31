package com.novelrealm.mobile.feature.reader.quote.sentence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChapterSentencesTest {
    @Test
    fun closingQuotesStayWithTheirDialogueAcrossSpacesAndDashes() {
        checkSentences("fr", "« Tu viens !? »", "— Peut-être…", "— Demain.", "« Bien.\u202f»")
        checkSentences("fr", "« Ici ! »", "« Là ? »", "— Non.")
        checkSentences("fr", "« Il dort. »", "Elle ouvrit la fenêtre.")
        checkSentences("en", "“Wait!”", "Mr. Jones turned.", "’Good night.’", "He left.")
        checkSentences("fr", "D’abord, je n’en crus pas mes yeux.", "Puis…", "Il revint.")
    }

    @Test
    fun aTitleStaysWithTheNameInTheMiddleOfASentence() {
        checkSentences("en", "The young curate came in, however, and Mrs. Westenra asked him to stay for supper.",
            "Dr. Seward left.")
        checkSentences("fr", "Il salua M. Durand.", "Il sourit.")
    }

    @Test
    fun punctuationAndWordsFollowTheLanguageOfTheChapter() {
        checkSentences("zh", "天黑了。", "谁来了？", "快走！", gap = "")
        checkSentences("ja", "「行く。」", "そう思った。", gap = "")
        checkSentences("ko", "눈이 왔다.", "문이 열렸다!")
        checkSentences("id", "Hari sudah malam.", "Kita pulang?")
    }

    @Test
    fun aHeadingAnUnfinishedLineAndASystemWindowCanStandAlone() {
        checkSentences("en", "Chapter Five")
        checkSentences("en", "[System: Level up!]", "A light appeared")
        checkSentences("en", "[Quest complete]", "A light appeared.")
        checkSentences("en", "At dawn...", "The road was empty")
    }

    @Test
    fun spacesPickTheCloserSentenceWithoutJoiningIt() {
        val blocks = listOf("  One.     Two.  ", "  ")
        val sentences = ChapterSentences(blocks, "en")

        assertEquals("One.", sentences.at(0, 0)?.textIn(blocks))
        assertEquals("One.", sentences.at(0, 7)?.textIn(blocks))
        assertEquals("Two.", sentences.at(0, 9)?.textIn(blocks))
        assertEquals("Two.", sentences.at(0, blocks.first().length)?.textIn(blocks))
        assertNull(sentences.at(1, 0))
    }

    private fun checkSentences(language: String, vararg parts: String, gap: String = " ") {
        val blocks = listOf(parts.joinToString(gap))
        val sentences = ChapterSentences(blocks, language)
        var start = 0

        for (part in parts) {
            for (offset in part.indices) {
                assertEquals(part, sentences.at(0, start + offset)?.textIn(blocks))
            }

            start += part.length + gap.length
        }
    }
}
