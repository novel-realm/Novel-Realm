package com.novelrealm.mobile.core.data.card.store.files

import com.novelrealm.mobile.core.data.passage.CardPassage

internal data class CardKeys(val quote: String?, val passage: String) {
    val current: String get() = quote ?: passage

    companion object {
        fun of(id: Long?, source: CardPassage): CardKeys {
            val text = "${source.novelId}/${source.chapter}/${source.original}"

            return CardKeys(id?.toString(), "passage-${CardFiles.hash(text)}")
        }

        private val PASSAGE_KEY = Regex("passage-[0-9a-f]{64}")

        fun passageKey(key: String?) = key?.takeIf(PASSAGE_KEY::matches)

        fun fromArchive(key: String): String? = when {
            key.startsWith("quote/") -> key.substringAfter('/').toLongOrNull()?.toString()
            key.startsWith("passage/") -> passageKey(key.replace('/', '-'))
            else -> null
        }
    }
}
