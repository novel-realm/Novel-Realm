package com.novelrealm.mobile.feature.messages.bubble

import com.novelrealm.client.model.ReplyResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.designsystem.shape.NrClusterPosition
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageClusterTest {
    private val sent = Instant.parse("2026-12-05T12:00:00Z")
    private val message = PendingMessage.from(MessageDraft("Hello")).bubble(1, 2).copy(id = 10,
        createdAt = sent.toString())

    private fun at(seconds: Long, sender: Long = 2) = message.copy(senderId = sender,
        createdAt = sent.plusSeconds(seconds).toString())

    @Test
    fun theSameSenderJoinsTheClusterOnlyWithinFiveMinutes() {
        assertTrue(continuesCluster(message, at(299), ZoneOffset.UTC))
        assertFalse(continuesCluster(message, at(300), ZoneOffset.UTC))
        assertFalse(continuesCluster(message, at(10, sender = 3), ZoneOffset.UTC))
        assertFalse(continuesCluster(null, message, ZoneOffset.UTC))
    }

    @Test
    fun aReplyStartsAClusterOfItsOwn() {
        val reply = at(10).copy(reply = ReplyResponse("Hi", 4, MessageKind.TEXT, false, 3))

        assertFalse(continuesCluster(message, reply, ZoneOffset.UTC))
    }

    @Test
    fun aDividerFollowsAnHourOfSilenceOrLocalMidnight() {
        val first = message.copy(createdAt = "2026-03-12T23:59:00+01:00")
        val second = message.copy(createdAt = "2026-03-13T00:01:00+01:00")

        assertTrue(needsDivider(null, message, ZoneOffset.UTC))
        assertTrue(needsDivider(message, at(3601), ZoneOffset.UTC))
        assertFalse(needsDivider(message, at(3600), ZoneOffset.UTC))
        assertTrue(needsDivider(first, second, ZoneOffset.ofHours(1)))
        assertFalse(needsDivider(first, second, ZoneOffset.UTC))
        assertFalse(continuesCluster(first, second, ZoneOffset.ofHours(1)))
    }

    @Test
    fun positionsShapeEachBubbleOfARun() {
        val run = listOf(message, at(60), at(120), at(200, sender = 3), at(4000))

        assertEquals(listOf(NrClusterPosition.First, NrClusterPosition.Middle, NrClusterPosition.Last,
            NrClusterPosition.Single, NrClusterPosition.Single), clusterPositions(run, ZoneOffset.UTC))
    }

    @Test
    fun editsExpireAtFifteenMinutesAndOnlyForSentText() {
        assertTrue(message.editable(sent.plusSeconds(899)))
        assertFalse(message.editable(sent.plusSeconds(900)))
        assertFalse(message.copy(removed = true).editable(sent))
        assertFalse(message.copy(id = 0).editable(sent))
        assertFalse(message.copy(kind = MessageKind.GIF).editable(sent))
        assertFalse(message.copy(createdAt = "invalid").editable(sent))
    }

    @Test
    fun oneToThreeEmojiAreDrawnLarge() {
        assertTrue(isEmojiOnly("❤️"))
        assertTrue(isEmojiOnly("😂😂"))
        assertTrue(isEmojiOnly(" 👍🏽🔥📚 "))
        assertTrue(isEmojiOnly("👨‍👩‍👧"))
    }

    @Test
    fun textFourEmojiOrNothingStayInABubble() {
        assertFalse(isEmojiOnly("😂😂😂😂"))
        assertFalse(isEmojiOnly("ok 👍"))
        assertFalse(isEmojiOnly("123"))
        assertFalse(isEmojiOnly(""))
        assertFalse(isEmojiOnly(null))
    }
}
