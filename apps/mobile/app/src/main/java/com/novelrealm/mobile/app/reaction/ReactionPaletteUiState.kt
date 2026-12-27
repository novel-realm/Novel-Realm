package com.novelrealm.mobile.app.reaction

import com.novelrealm.mobile.core.data.emoji.EmojiEntry
import com.novelrealm.mobile.core.data.emoji.EmojiGroup
import com.novelrealm.mobile.core.data.emoji.EmojiSearchResult
import com.novelrealm.mobile.core.data.emoji.ReactionPaletteSnapshot
import com.novelrealm.mobile.core.ui.emoji.palette.EmojiChoice
import com.novelrealm.mobile.core.ui.emoji.palette.EmojiSearchResults
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPaletteEvents
import java.util.Locale

/** The catalog and the reader's emoji, and the results of the query typed in the picker. */
data class ReactionPaletteUiState(
    val snapshot: ReactionPaletteSnapshot = ReactionPaletteSnapshot(),
    val search: EmojiSearchResult = EmojiSearchResult(),
)

/** The palette the pickers draw, each emoji with the skin tone the reader chose, named in the language of the app. */
internal fun ReactionPaletteUiState.toPalette(events: ReactionPaletteEvents, locale: Locale): ReactionPalette {
    val tones = snapshot.tones
    val choice = { entry: EmojiEntry -> entry.toChoice(tones, locale) }
    val defaults = ReactionPalette()

    return ReactionPalette(
        frequent = snapshot.frequent.map(choice).ifEmpty { defaults.frequent },
        categories = EmojiGroup.entries.map { group -> snapshot.groups[group].orEmpty().map(choice) },
        results = EmojiSearchResults(search.query, search.entries.map(choice)),
        names = snapshot.groups.values.flatten().flatMap { entry ->
            (listOf(entry.emoji) + entry.variants).map { it to entry.nameIn(locale) }
        }.toMap(),
        events = events,
    )
}

private fun EmojiEntry.toChoice(tones: Map<String, String>, locale: Locale) =
    EmojiChoice(emoji = tones[emoji]?.takeIf(variants::contains) ?: emoji, base = emoji, variants = variants,
        name = nameIn(locale))
