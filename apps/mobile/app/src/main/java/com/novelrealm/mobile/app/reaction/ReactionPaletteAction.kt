package com.novelrealm.mobile.feature.reader.reaction

sealed interface ReactionPaletteAction {
    /** The reader put a reaction: it climbs in the quick bar. */
    data class Use(val emoji: String) : ReactionPaletteAction

    data class ChooseTone(val base: String, val variant: String) : ReactionPaletteAction

    data class Search(val query: String) : ReactionPaletteAction
}
