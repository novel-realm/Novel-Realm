package com.novelrealm.mobile.feature.messages.bubble

import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.mobile.core.designsystem.shape.NrClusterPosition
import com.novelrealm.mobile.core.ui.date.parseInstant
import java.text.BreakIterator
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

private const val CLUSTER_MINUTES = 5L
private const val DIVIDER_HOURS = 1L
private const val LARGEST_EMOJI_RUN = 3

/** Whether a time divider goes before [message], the one before it being [previous]. */
internal fun needsDivider(previous: DirectMessageResponse?, message: DirectMessageResponse, zone: ZoneId): Boolean =
    previous == null || sentTimes(previous, message)?.let { (before, at) ->
        Duration.between(before, at) > Duration.ofHours(DIVIDER_HOURS) ||
            before.atZone(zone).toLocalDate() != at.atZone(zone).toLocalDate()
    } == true

/** Text from the same sender joins for five minutes. An attachment, a reply or midnight breaks the run. */
internal fun continuesCluster(previous: DirectMessageResponse?, message: DirectMessageResponse, zone: ZoneId): Boolean {
    if (previous == null || previous.senderId != message.senderId || message.reply != null) return false

    val text = previous.kind == MessageKind.TEXT && message.kind == MessageKind.TEXT

    return text && !needsDivider(previous, message, zone) && sentTimes(previous, message)?.let { (before, at) ->
        Duration.between(before, at) < Duration.ofMinutes(CLUSTER_MINUTES)
    } == true
}

/** When [previous] then [message] were sent, or null when either date does not parse. */
private fun sentTimes(previous: DirectMessageResponse, message: DirectMessageResponse): Pair<Instant, Instant>? {
    val before = parseInstant(previous.createdAt)
    val at = parseInstant(message.createdAt)

    return if (before != null && at != null) before to at else null
}

/** The place of each message of [chronological] in its cluster, in the same order. */
internal fun clusterPositions(chronological: List<DirectMessageResponse>, zone: ZoneId): List<NrClusterPosition> =
    chronological.indices.map { index ->
        val message = chronological[index]
        val joinsPrevious = continuesCluster(chronological.getOrNull(index - 1), message, zone)
        val joinsNext = chronological.getOrNull(index + 1)?.let { continuesCluster(message, it, zone) } == true

        when {
            joinsPrevious && joinsNext -> NrClusterPosition.Middle
            joinsPrevious -> NrClusterPosition.Last
            joinsNext -> NrClusterPosition.First
            else -> NrClusterPosition.Single
        }
    }

/** One to three emoji and nothing else, which a chat draws large and without a bubble. */
internal fun isEmojiOnly(text: String?): Boolean {
    val value = text?.trim().orEmpty()

    if (value.isEmpty()) return false

    val graphemes = BreakIterator.getCharacterInstance().run {
        setText(value)
        generateSequence(first()) { next().takeIf { boundary -> boundary != BreakIterator.DONE } }
            .zipWithNext { start, end -> value.substring(start, end) }.toList()
    }

    return graphemes.size in 1..LARGEST_EMOJI_RUN && graphemes.all(::isEmojiCluster)
}

private fun isEmojiCluster(cluster: String): Boolean {
    if (cluster.isBlank()) return false

    val first = cluster.codePointAt(0)
    val type = Character.getType(first)

    return type == Character.OTHER_SYMBOL.toInt() || type == Character.SURROGATE.toInt() ||
        Character.isSupplementaryCodePoint(first) && !Character.isLetterOrDigit(first) ||
        cluster.codePoints().anyMatch { it == VARIATION_EMOJI || it == KEYCAP }
}

private const val VARIATION_EMOJI = 0xFE0F
private const val KEYCAP = 0x20E3
