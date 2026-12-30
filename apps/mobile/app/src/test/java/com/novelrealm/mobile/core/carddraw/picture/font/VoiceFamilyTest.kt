package com.novelrealm.mobile.core.carddraw.picture.font

import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceFamilyTest {
    private val coverage = VoiceCoverage { File("src/main/assets/$FONT_FOLDER", it).inputStream() }

    @Test
    fun keepsTheEightVoicesForFrenchEnglishPolishTurkishAndSystemEmoji() {
        val sample = "« Où est l’été ? » It’s here. Zażółć gęślą jaźń. Türkçe ıİş. 👩🏽‍🚀 ❤️"

        assertEquals(CardVoice.entries, coverage.choices(sample))
    }

    @Test
    fun checksTheLettersOfThePassageIncludingDecomposedMarks() {
        val vietnamese = listOf(CardVoice.ROMAN, CardVoice.TENDER, CardVoice.POSTER,
            CardVoice.SYSTEM, CardVoice.HANDWRITTEN)

        assertEquals(vietnamese, coverage.choices("Tiếng Việt"))
        assertEquals(vietnamese, coverage.choices("Tie\u0302\u0301ng Vie\u0323\u0302t"))
        assertEquals(listOf(CardVoice.SYSTEM), coverage.choices("ภาษาไทย"))
        assertEquals(CardVoice.SYSTEM, coverage.resolve(CardVoice.EPIC, "ภาษาไทย"))
        assertEquals(CardVoice.TENDER, coverage.resolve(CardVoice.TENDER, "Tiếng Việt"))
    }

    @Test
    fun theFixedSealAndPosterFacesRetainTheirBasicMultilingualPlaneMappings() {
        val root = File("src/main/assets/$FONT_FOLDER")
        val seal = fontCoverage(root.resolve("EB Garamond/EBGaramond-Bold.ttf").inputStream())
        val poster = fontCoverage(root.resolve(VoiceFamily.LEAGUE.regular).inputStream())

        assertEquals(2063, seal.cardinality())
        assertEquals(469, poster.cardinality())
    }

    @Test
    fun usesTheSystemFallbackForScriptsOutsideTheEightVoices() {
        val scripts = listOf("Завтра", "Ελληνικά", "汉字", "あした", "내일", "الليل", "A𠀋")

        for (text in scripts) {
            assertTrue(coverage.choices(text).isEmpty())
            assertEquals(CardVoice.ROMAN, coverage.resolve(CardVoice.MODERN, text))
        }
    }
}
