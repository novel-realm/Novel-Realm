package com.novelrealm.mobile.feature.forge.edit

import com.novelrealm.mobile.core.data.card.recipe.CardCredits

/** What a signature can say. */
internal enum class CreditLine {
    TITLE, CHAPTER, AUTHOR, READER;

    fun of(credits: CardCredits): Boolean = when (this) {
        TITLE -> credits.title
        CHAPTER -> credits.chapter
        AUTHOR -> credits.author
        READER -> credits.reader
    }

    fun turned(credits: CardCredits): CardCredits = when (this) {
        TITLE -> credits.copy(title = !credits.title)
        CHAPTER -> credits.copy(chapter = !credits.chapter)
        AUTHOR -> credits.copy(author = !credits.author)
        READER -> credits.copy(reader = !credits.reader)
    }
}
