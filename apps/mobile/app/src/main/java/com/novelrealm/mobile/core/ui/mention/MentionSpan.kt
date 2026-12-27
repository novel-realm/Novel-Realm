package com.novelrealm.mobile.core.ui.mention

import com.novelrealm.client.model.DirectMentionResponse
import com.novelrealm.client.model.MentionResponse

/** A mention of a private message, by the name its text has; one kept by an older version was written as the pseudo. */
internal fun DirectMentionResponse.asWritten() = MentionResponse(handle ?: pseudo, pseudo, id)

internal data class MentionSpan(val start: Int, val end: Int, val userId: Long) {

    fun overlaps(other: MentionSpan): Boolean = start < other.end && other.start < end
}

/**
 * Every occurrence of each `@handle` in [body], without overlap, in reading order.
 *
 * The handle is the name as written at publication. The current pseudo can change after the member renames it.
 */
internal fun findMentionSpans(body: String, mentions: List<MentionResponse>): List<MentionSpan> =
    findMentionSpans(body, mentions.writtenHandles())

internal fun List<MentionResponse>.writtenHandles(): Map<Long, String> =
    filter { it.pseudo.isNotBlank() }.associate { it.userId to it.handle }

/** Match the API's word boundaries. A multi-word handle claims its entire span before a shorter name can match. */
internal fun findMentionSpans(body: String, handles: Map<Long, String>): List<MentionSpan> =
    handles.entries
        .filter { it.value.isNotBlank() }
        .sortedByDescending { it.value.length }
        .fold(emptyList<MentionSpan>()) { taken, (id, handle) ->
            taken + occurrences(body, id, handle).filter { span -> taken.none(span::overlaps) }
        }
        .sortedBy { it.start }

private fun occurrences(body: String, userId: Long, handle: String): Sequence<MentionSpan> {
    val pattern = Regex("""(?<![\p{L}\p{N}_])@${Regex.escape(handle)}(?![\p{L}\p{N}_'’-])""")

    return pattern.findAll(body).map { MentionSpan(it.range.first, it.range.last + 1, userId) }
}
