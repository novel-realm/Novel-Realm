package com.novelrealm.mobile.core.ui.mention

import com.novelrealm.client.model.MentionResponse
import org.junit.Assert.assertEquals
import org.junit.Test

private const val JEAN_ID = 1L
private const val JEAN_PIERRE_ID = 2L

class MentionSpanTest {

    @Test
    fun findMentionSpansMarksEveryOccurrenceInReadingOrder() {
        val spans = findMentionSpans("@Ana salue @Ana", listOf(mention(JEAN_ID, "Ana")))

        assertEquals(listOf(MentionSpan(0, 4, JEAN_ID), MentionSpan(11, 15, JEAN_ID)), spans)
    }

    @Test
    fun aLinkDoesNotExtendToPartOfAnotherHandleOrEmail() {
        val body = "(@Jean), @Jean-Pierre @Jeanne @Jean_2 @Jean2 @Jean’s @Jean's mail@Jean"

        assertEquals(listOf(MentionSpan(1, 6, JEAN_ID)), findMentionSpans(body, listOf(mention(JEAN_ID, "Jean"))))
    }

    @Test
    fun findMentionSpansGivesTheLongerHandleTheOverlappingText() {
        val mentions = listOf(
            mention(JEAN_ID, "Jean"),
            mention(JEAN_PIERRE_ID, "Jean-Pierre"),
        )

        val spans = findMentionSpans("@Jean-Pierre et @Jean", mentions)

        assertEquals(listOf(MentionSpan(0, 12, JEAN_PIERRE_ID), MentionSpan(16, 21, JEAN_ID)), spans)
    }

    @Test
    fun findMentionSpansSkipsBlankHandlesAndHandlesAbsentFromTheBody() {
        val mentions = listOf(
            mention(JEAN_ID, " "),
            mention(JEAN_PIERRE_ID, "Zoé"),
        )

        assertEquals(emptyList<MentionSpan>(), findMentionSpans("@ Jean", mentions))
    }

    @Test
    fun anOldMentionWithoutAProfileStaysPlainText() {
        val formerReader = mention(JEAN_ID, "Jean").copy(pseudo = "")

        assertEquals(emptyList<MentionSpan>(), findMentionSpans("Salut @Jean", listOf(formerReader)))
    }

    @Test
    fun findMentionSpansMatchesHandlesLiterallyEvenWithRegexCharacters() {
        val spans = findMentionSpans("salut @a.b*", listOf(mention(JEAN_ID, "a.b*")))

        assertEquals(listOf(MentionSpan(6, 11, JEAN_ID)), spans)
    }

    private fun mention(userId: Long, handle: String) =
        MentionResponse(handle = handle, pseudo = handle, userId = userId)
}
