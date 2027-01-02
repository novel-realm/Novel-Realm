// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/util/system/LocaleHelper.kt.
// Modified for Novel Realm: the language names and their order only; the names of the groups that are no language
// are the screen's, in the language of the app.
package com.novelrealm.mobile.core.data.source.sources

import java.util.Locale

/** The language codes of the sources, and how Explorer names and orders them. */
object SourceLanguages {

    /** The sites of several languages. */
    const val MULTI = "all"

    const val OTHER = "other"

    /** The group of the source used last, at the top of the list of sources. */
    const val LAST_USED = "last_used"

    /** The group of the pinned sources, under the one used last. */
    const val PINNED = "pinned"

    /** The sites of several languages first, then the languages by their own name. */
    val order: Comparator<String> = compareBy<String> { it != MULTI }.thenBy(::displayName).thenBy { it }

    fun enabledFirst(enabled: Set<String>): Comparator<String> = compareBy<String> { it !in enabled }.then(order)

    /** [language] named in itself, as « Français » or « English ». */
    fun displayName(language: String): String {
        val locale = when (language) {
            "zh-CN" -> Locale.forLanguageTag("zh-Hans")
            "zh-TW" -> Locale.forLanguageTag("zh-Hant")
            else -> Locale.forLanguageTag(language)
        }

        return locale.getDisplayName(locale).replaceFirstChar { it.uppercase(locale) }
    }
}
