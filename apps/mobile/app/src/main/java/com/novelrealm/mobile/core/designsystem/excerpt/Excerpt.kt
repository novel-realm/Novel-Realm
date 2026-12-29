package com.novelrealm.mobile.core.designsystem.excerpt

// Spelled out: on Android `\s` also takes the no-break spaces, which hold « and ? to their words in French.
private val blanks = Regex("""[ \t\n\r]+""")

/** These words on running lines: paragraphs follow one another, so that none of the few lines of a preview is empty. */
fun String.onRunningLines(): String = replace(blanks, " ").trim()

/** The start of these words [onRunningLines], cut with an ellipsis after [length] characters, an emoji being one. */
fun String.excerpt(length: Int): String {
    val line = onRunningLines()

    if (line.codePointCount(0, line.length) <= length) return line

    return line.substring(0, line.offsetByCodePoints(0, length)).trimEnd() + "…"
}
