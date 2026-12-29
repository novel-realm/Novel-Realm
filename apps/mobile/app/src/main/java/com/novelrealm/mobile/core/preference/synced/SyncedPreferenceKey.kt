package com.novelrealm.mobile.core.preference.synced

/**
 * The preferences that follow the member from one device to another, decision D10 of the local-first plan: today's
 * synced theme and reader settings, the shelf a novel is added to, whether to ask for it, and the chapter-list
 * settings a new novel starts with. [key] is both the preference's key and the name the server keeps it under in
 * `member_preference`; [kind] is the type its value has, so that the sync writes it as a JSON value of that type.
 *
 * Every other preference stays on the device, most in the settings of the account. The preference classes take these
 * keys from here, so that the list and the preferences it names cannot drift apart.
 */
enum class SyncedPreferenceKey(val key: String, val kind: Kind) {
    THEME_MODE("themeMode", Kind.STRING),
    APP_THEME("appTheme", Kind.STRING),
    PURE_BLACK("pureBlack", Kind.BOOLEAN),
    READER_THEME("reader.themeId", Kind.STRING),
    READER_FONT("reader.fontId", Kind.STRING),
    READER_FONT_SIZE("reader.fontSize", Kind.INT),
    READER_LINE_HEIGHT("reader.lineHeight", Kind.FLOAT),
    READER_PARAGRAPH_GAP("reader.paragraphGap", Kind.FLOAT),
    READER_JUSTIFY("reader.justify", Kind.BOOLEAN),
    READER_KEEP_SCREEN_ON("reader.keepScreenOn", Kind.BOOLEAN),
    READER_FULLSCREEN("reader.fullscreen", Kind.BOOLEAN),
    READER_MARGIN("reader.margin", Kind.INT),
    IN_TEXT_COMMENTS("inTextComments", Kind.BOOLEAN),
    IN_TEXT_REACTIONS("inTextReactions", Kind.BOOLEAN),
    IN_TEXT_QUOTES("inTextQuotes", Kind.BOOLEAN),

    /** The uuid of the category a novel joins when it enters the library, empty for the default category. */
    DEFAULT_CATEGORY("defaultCategory", Kind.STRING),
    ASK_CATEGORY("askCategory", Kind.BOOLEAN),
    DEFAULT_CHAPTER_FILTER_READ("defaultChapterFilterRead", Kind.LONG),
    DEFAULT_CHAPTER_FILTER_DOWNLOADED("defaultChapterFilterDownloaded", Kind.LONG),
    DEFAULT_CHAPTER_FILTER_BOOKMARKED("defaultChapterFilterBookmarked", Kind.LONG),
    DEFAULT_CHAPTER_SORT("defaultChapterSort", Kind.LONG),
    DEFAULT_CHAPTER_DISPLAY("defaultChapterDisplay", Kind.LONG),
    DEFAULT_CHAPTER_SORT_DIRECTION("defaultChapterSortDirection", Kind.LONG),
    ;

    enum class Kind { BOOLEAN, INT, LONG, FLOAT, STRING }

    companion object {
        val keys: Set<String> = entries.mapTo(mutableSetOf()) { it.key }

        fun of(key: String): SyncedPreferenceKey? = entries.firstOrNull { it.key == key }
    }
}
