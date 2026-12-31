package com.novelrealm.mobile.core.preference.reader

import androidx.annotation.StringRes
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.ui.readertext.ReaderType
import com.novelrealm.mobile.core.ui.readertext.ReaderTypeface

// The ids are those of the web client (apps/web/src/features/profile/preferences.ts), which the account keeps.

/** The colours of the reader page, independent of the theme of the app. */
enum class ReaderTheme(val id: String, @param:StringRes val label: Int) {
    LIGHT("clair", R.string.kit_theme_light_label),
    SEPIA("sepia", R.string.kit_theme_sepia_label),
    DARK("sombre", R.string.kit_theme_dark_label),
    OLED("oled", R.string.kit_theme_pure_black_label);

    companion object {
        fun fromId(id: String?): ReaderTheme = entries.firstOrNull { it.id == id } ?: LIGHT
    }
}

enum class ReaderFont(val id: String, @param:StringRes val label: Int) {
    SANS("sans", R.string.kit_theme_sans_serif_label),
    SERIF("serif", R.string.kit_theme_serif_label),
    MONO("mono", R.string.kit_theme_monospace_label);

    companion object {
        fun fromId(id: String?): ReaderFont = entries.firstOrNull { it.id == id } ?: SANS
    }
}

/**
 * The reading comfort settings, all at once, as [ReaderPreferences] holds them. Their ranges are those of the web
 * client, so that a value stays valid on both sides.
 *
 * [keepScreenOn], [fullscreen] and [margin] are keys of the app alone: the web client sets the width of a line by named
 * steps (`widthId`), which make no sense on a phone. [inTextComments], [inTextReactions] and [inTextQuotes] are
 * independent of each other: turning off the comment threads in the text keeps the reactions.
 */
data class ReaderSettings(
    val fontSize: Int = 17,
    val lineHeight: Float = 1.6f,
    val paragraphGap: Float = 1.0f,
    val font: ReaderFont = ReaderFont.SANS,
    val justify: Boolean = false,
    val theme: ReaderTheme = ReaderTheme.LIGHT,
    val keepScreenOn: Boolean = true,
    val fullscreen: Boolean = true,
    val volumeKeys: Boolean = false,
    val volumeKeysInverted: Boolean = false,
    val margin: Int = 20,
    val inTextComments: Boolean = true,
    val inTextReactions: Boolean = true,
    val inTextQuotes: Boolean = true,
) {
    /** What of these settings shapes the paragraphs, for the reader to draw them and for the warm-up to measure. */
    val type: ReaderType
        get() = ReaderType(fontSize, lineHeight, when (font) {
            ReaderFont.SANS -> ReaderTypeface.SANS
            ReaderFont.SERIF -> ReaderTypeface.SERIF
            ReaderFont.MONO -> ReaderTypeface.MONO
        }, justify, margin)

    companion object {
        val DEFAULT = ReaderSettings()
        val FONT_SIZE_RANGE = 14f..30f
        val LINE_HEIGHT_RANGE = 1.3f..2.4f
        val PARAGRAPH_GAP_RANGE = 0.4f..2.4f
        val MARGIN_RANGE = 0f..40f
    }
}
