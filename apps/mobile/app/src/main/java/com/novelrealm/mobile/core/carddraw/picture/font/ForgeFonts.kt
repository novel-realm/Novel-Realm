package com.novelrealm.mobile.core.carddraw.picture.font

import android.content.res.AssetManager
import android.graphics.Typeface
import com.novelrealm.mobile.core.carddraw.press.CardFonts
import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import java.util.concurrent.ConcurrentHashMap

internal const val FONT_FOLDER = "cards/fonts/"
private const val CAPTION_WEIGHT = 430
private const val TITLE_WEIGHT = 600
private const val CAPTION_SIZE = 34
private const val TITLE_SIZE = 38
private const val DISPLAY_SIZE = 72
private const val SAMPLE_SIZE = 20

/** Shared by the drawing workers and the type picker. The system supplies scripts absent from all eight voices. */
class ForgeFonts(private val assets: AssetManager) : CardFonts {
    private val coverage = VoiceCoverage { assets.open(FONT_FOLDER + it) }
    private val faces = ConcurrentHashMap<Pair<String, String?>, Typeface>()

    override val relic by lazy { load("Cormorant SC/CormorantSC-SemiBold.ttf", null) }
    override val seal by lazy { load("EB Garamond/EBGaramond-Bold.ttf", null) }
    override val page by lazy { load(VoiceFamily.NEWSREADER.regular, "'wght' 500, 'opsz' 18") }

    override fun voices(text: String): List<CardVoice> = coverage.choices(text).ifEmpty { listOf(CardVoice.ROMAN) }

    override fun resolve(voice: CardVoice, text: String): CardVoice = coverage.resolve(voice, text)

    override fun face(voice: CardVoice, weight: Int, italic: Boolean): Typeface =
        face(voice.style.copy(weight = weight, italic = italic), opticalSize(weight))

    override fun sample(voice: CardVoice): Typeface = face(voice.style, SAMPLE_SIZE)

    private fun face(style: VoiceStyle, opticalSize: Int): Typeface {
        val family = style.family
        val path = if (style.italic) family.italic else family.regular
        val settings = when (family) {
            VoiceFamily.NEWSREADER -> "'wght' ${style.weight}, 'opsz' $opticalSize"
            VoiceFamily.CASLON, VoiceFamily.SCHIBSTED -> "'wght' ${style.weight}"
            else -> null
        }

        return faces.computeIfAbsent(path to settings) { load(path, settings) }
    }

    private fun load(path: String, settings: String?): Typeface {
        val builder = Typeface.Builder(assets, FONT_FOLDER + path)

        if (settings != null) builder.setFontVariationSettings(settings)

        return builder.setFallback("serif").build()
    }

    // Body widths are measured at display size. Titles and captions keep the optical size of their actual line.
    private fun opticalSize(weight: Int): Int = when (weight) {
        CAPTION_WEIGHT -> CAPTION_SIZE
        TITLE_WEIGHT -> TITLE_SIZE
        else -> DISPLAY_SIZE
    }
}
