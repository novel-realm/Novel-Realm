package com.novelrealm.mobile.core.ui.mention

private const val MENTION_TRIGGER = '@'

/** Past this length, what follows the `@` is no longer a pseudo being typed. */
private const val MAX_QUERY_LENGTH = 30

data class MentionToken(val start: Int, val query: String)

fun activeMentionToken(draft: String, caret: Int = draft.length): MentionToken? {
    val typed = draft.substring(0, caret.coerceIn(0, draft.length))
    val triggerIndex = typed.lastIndexOf(MENTION_TRIGGER)
    val opensWord = triggerIndex == 0 || (triggerIndex > 0 && typed[triggerIndex - 1].isWhitespace())

    val query = typed.substring(triggerIndex + 1)

    return MentionToken(triggerIndex, query).takeIf { opensWord && query.length <= MAX_QUERY_LENGTH && '\n' !in query }
}

data class MentionEdit(val text: String, val caret: Int)

fun replaceMention(draft: String, caret: Int, pseudo: String): MentionEdit {
    val token = activeMentionToken(draft, caret) ?: return MentionEdit(draft, caret)
    val start = token.start + 1
    val matchesName = draft.regionMatches(start, pseudo, 0, pseudo.length, ignoreCase = true)
    val right = if (matchesName) maxOf(caret, start + pseudo.length) else caret
    val end = draft.indexOfFirstFrom(right) { !it.isLetterOrDigit() && it !in "_-’'" }

    val prefix = draft.take(token.start) + MENTION_TRIGGER + pseudo
    val suffix = draft.drop(end)

    return when {
        suffix.startsWith(' ') -> MentionEdit(prefix + suffix, prefix.length + 1)
        suffix.isEmpty() -> MentionEdit("$prefix ", prefix.length + 1)
        else -> MentionEdit(prefix + suffix, prefix.length)
    }
}

private fun String.indexOfFirstFrom(start: Int, predicate: (Char) -> Boolean): Int =
    (start.coerceIn(0, length) until length).firstOrNull { predicate(this[it]) } ?: length

fun insertMentionTrigger(draft: String, caret: Int): MentionEdit {
    val at = caret.coerceIn(0, draft.length)
    val prefix = draft.take(at)
    val trigger = if (prefix.isEmpty() || prefix.last().isWhitespace()) "@" else " @"

    return MentionEdit(prefix + trigger + draft.drop(at), at + trigger.length)
}

fun withMentionTrigger(draft: String): String = insertMentionTrigger(draft, draft.length).text
