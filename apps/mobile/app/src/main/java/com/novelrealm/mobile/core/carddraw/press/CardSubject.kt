package com.novelrealm.mobile.core.carddraw.press

import android.content.res.Resources
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.novel.chapterLine

/** [chapter] and [reader] are ready to print. [before] and [after] are adjacent text from the same chapter. */
data class CardSubject(
    val words: String,
    val title: String,
    val chapter: String,
    val author: String = "",
    val reader: String = "",
    val language: String = "en",
    val before: String = "",
    val after: String = "",
    val adapted: String = title,
    val titledChapter: String = chapter,
) {
    companion object {
        fun from(passage: CardPassage, reader: String?, resources: Resources): CardSubject {
            val number = passage.sourceNumber
            val chapter = chapterLine(if (number == null) passage.chapterTitle else "", number)

            return CardSubject(
                words = passage.original,
                title = passage.novel,
                chapter = chapter.resolve(resources),
                author = passage.author.orEmpty(),
                reader = if (reader.isNullOrBlank()) "" else resources.getString(R.string.ui_card_by_label, reader),
                language = passage.novelRef?.language ?: resources.configuration.locales[0].toLanguageTag(),
                adapted = resources.getString(R.string.ui_card_adapted_label, passage.novel),
                titledChapter = chapterLine(passage.chapterTitle, number).resolve(resources),
            )
        }
    }
}
