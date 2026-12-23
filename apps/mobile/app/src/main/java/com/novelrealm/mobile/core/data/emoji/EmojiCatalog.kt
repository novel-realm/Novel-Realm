package com.novelrealm.mobile.core.data.emoji

import java.util.Locale

private const val FIELD_SEPARATOR = '\t'
private const val LABEL_SEPARATOR = '|'
private const val FIELD_COUNT = 5

/** The Unicode groups of the picker, in Unicode's order; the code is the one of the asset. */
enum class EmojiGroup(val code: String) {
    Smileys("smileys"),
    People("people"),
    Nature("nature"),
    Food("food"),
    Travel("travel"),
    Activities("activities"),
    Objects("objects"),
    Symbols("symbols"),
    Flags("flags"),
    ;

    companion object {
        fun fromCode(code: String): EmojiGroup? = entries.firstOrNull { it.code == code }
    }
}

/** A base emoji, its skin tone variants (empty when it has none), its French name and keywords, its English name. */
data class EmojiEntry(
    val emoji: String,
    val group: EmojiGroup,
    val variants: List<String>,
    val name: String,
    val keywords: List<String>,
    val englishName: String,
) {
    /** The French name in French, the English one in any other language, as the texts of the app fall back. */
    fun nameIn(locale: Locale): String = if (locale.language == Locale.FRENCH.language) name else englishName
}

/** Every emoji the device can draw, in CLDR order, the order of Unicode's own palettes. */
class EmojiCatalog(val entries: List<EmojiEntry>) {

    val groups: Map<EmojiGroup, List<EmojiEntry>> = entries.groupBy { it.group }

    private val byEmoji: Map<String, EmojiEntry> =
        entries.flatMap { entry -> (listOf(entry.emoji) + entry.variants).map { it to entry } }.toMap()

    /** The base entry of an emoji or of one of its variants. */
    fun entryOf(emoji: String): EmojiEntry? = byEmoji[emoji]

    companion object {
        /**
         * Reads the lines of `assets/emoji/emoji.tsv`, written by `mise app:emoji-data`. An emoji the device cannot
         * draw, as a new one on an older Android, is left out rather than shown as a blank square.
         */
        fun parse(lines: Sequence<String>, drawable: (String) -> Boolean): EmojiCatalog {
            val entries = lines.mapNotNull(::parseEmojiLine)
                .filter { drawable(it.emoji) }
                .map { entry -> entry.copy(variants = entry.variants.filter(drawable)) }
                .toList()

            return EmojiCatalog(entries)
        }
    }
}

internal fun parseEmojiLine(line: String): EmojiEntry? {
    val fields = line.split(FIELD_SEPARATOR)
    val group = fields.getOrNull(1)?.let(EmojiGroup::fromCode)

    if (fields.size != FIELD_COUNT || group == null || fields[0].isEmpty()) return null

    val label = fields[3].split(LABEL_SEPARATOR)

    return EmojiEntry(
        emoji = fields[0],
        group = group,
        variants = fields[2].split(' ').filter { it.isNotEmpty() },
        name = label.first(),
        keywords = label.drop(1),
        englishName = fields[4],
    )
}
