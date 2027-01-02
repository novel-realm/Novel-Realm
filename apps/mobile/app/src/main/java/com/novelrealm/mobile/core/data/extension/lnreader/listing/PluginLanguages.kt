package com.novelrealm.mobile.core.data.extension.lnreader.listing

import com.novelrealm.mobile.core.data.source.sources.SourceLanguages

/** The marks some names carry to be read from right to left. */
private val DIRECTION_MARKS = Regex("[\u200E\u200F]")

/** The names the lists of LNReader give to the languages, with the code Explorer files each one under. */
private val CODES = mapOf(
    "Bahasa Indonesia" to "id",
    "English" to "en",
    "Español" to "es",
    "Français" to "fr",
    "Polski" to "pl",
    "Português" to "pt",
    "Tiếng Việt" to "vi",
    "Türkçe" to "tr",
    "Русский" to "ru",
    "Українська" to "uk",
    "العربية" to "ar",
    "বাংলা" to "bn",
    "ไทย" to "th",
    "中文, 汉语, 漢語" to "zh",
    "日本語" to "ja",
    "조선말, 한국어" to "ko",
    "Multi" to SourceLanguages.MULTI,
)

/** The code of the language a list calls [name]. */
internal fun languageCode(name: String): String =
    CODES[name.replace(DIRECTION_MARKS, "").trim()] ?: SourceLanguages.OTHER
