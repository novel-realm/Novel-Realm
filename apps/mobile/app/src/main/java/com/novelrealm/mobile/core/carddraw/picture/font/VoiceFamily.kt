package com.novelrealm.mobile.core.carddraw.picture.font

import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import java.io.InputStream
import java.text.Normalizer
import java.util.BitSet

private val VARIATION_SELECTORS = 0xFE00..0xFE0F
private val MISPLACED_QUOTES = mapOf('“' to '”', '”' to '“')

internal enum class VoiceFamily(val regular: String, val italic: String = regular) {
    NEWSREADER("Newsreader/Newsreader.ttf", "Newsreader/Newsreader-Italic.ttf"),
    CASLON("Libre Caslon Condensed/Caslon.ttf", "Libre Caslon Condensed/Caslon-Italic.ttf"),
    SCHIBSTED("Schibsted Grotesk/Schibsted.ttf"),
    LEAGUE("League Gothic/LeagueGothic-Regular.ttf"),
    ORTICA("Ortica/Ortica.otf"),
    CHAKRA("Chakra Petch/Chakra.ttf"),
    SQUARE_PEG("Square Peg/SquarePeg.ttf"),
}

internal data class VoiceStyle(
    val family: VoiceFamily,
    val weight: Int,
    val tracking: Float,
    val leading: Float,
    val maximum: Float,
    val italic: Boolean = false,
)

private val styles = CardVoice.entries.associateWith { voice ->
    when (voice) {
        CardVoice.ROMAN -> VoiceStyle(VoiceFamily.NEWSREADER, 440, -.015f, 1.14f, 122f)
        CardVoice.TENDER -> VoiceStyle(VoiceFamily.NEWSREADER, 380, -.012f, 1.15f, 122f, italic = true)
        CardVoice.ELEGANT -> VoiceStyle(VoiceFamily.CASLON, 460, -.008f, 1.08f, 130f)
        CardVoice.MODERN -> VoiceStyle(VoiceFamily.SCHIBSTED, 640, -.035f, 1.07f, 112f)
        CardVoice.POSTER -> VoiceStyle(VoiceFamily.LEAGUE, 400, .004f, 1.02f, 220f)
        CardVoice.EPIC -> VoiceStyle(VoiceFamily.ORTICA, 700, -.006f, 1.1f, 112f)
        CardVoice.SYSTEM -> VoiceStyle(VoiceFamily.CHAKRA, 500, 0f, 1.2f, 92f)
        CardVoice.HANDWRITTEN -> VoiceStyle(VoiceFamily.SQUARE_PEG, 400, 0f, 1f, 165f)
    }
}

internal val CardVoice.style: VoiceStyle get() = styles.getValue(this)

/** The letters to ask the font for: Square Peg draws “ in the place of ”, and ” in the place of “. */
internal fun CardVoice.glyphs(text: String): String {
    if (style.family != VoiceFamily.SQUARE_PEG) return text

    return text.map { MISPLACED_QUOTES[it] ?: it }.joinToString("")
}

internal class VoiceCoverage(open: (String) -> InputStream) {
    private val families = VoiceFamily.entries.associateWith { family ->
        lazy {
            val glyphs = fontCoverage(open(family.regular))

            if (family.italic != family.regular) glyphs.and(fontCoverage(open(family.italic)))

            glyphs
        }
    }

    fun choices(text: String): List<CardVoice> {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFC)

        return CardVoice.entries.filter { families.getValue(it.style.family).value.covers(normalized) }
    }

    fun resolve(voice: CardVoice, text: String): CardVoice {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFC)

        if (families.getValue(voice.style.family).value.covers(normalized)) return voice

        return CardVoice.entries.firstOrNull { families.getValue(it.style.family).value.covers(normalized) }
            ?: CardVoice.ROMAN
    }
}

private fun BitSet.covers(text: String): Boolean {
    var index = 0

    while (index < text.length) {
        val code = text.codePointAt(index)

        if (needsGlyph(code) && !get(code)) return false

        index += Character.charCount(code)
    }

    return true
}

// Emoji and their variation selectors come from the system with every voice.
private fun needsGlyph(code: Int): Boolean =
    Character.isLetterOrDigit(code) || Character.getType(code) == Character.COMBINING_SPACING_MARK.toInt() ||
        (Character.getType(code) == Character.NON_SPACING_MARK.toInt() && code !in VARIATION_SELECTORS)
