package com.novelrealm.mobile.feature.messages.thread

import com.novelrealm.client.model.DeliveryStatus
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.designsystem.text.UiText
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineItemsTest {
    private val sent = Instant.parse("2026-12-05T12:00:00Z")
    private val peer = 2L

    private fun message(id: Long, sender: Long, seconds: Long) =
        PendingMessage.from(MessageDraft("Hi")).bubble(1, sender)
            .copy(id = id, createdAt = sent.plusSeconds(seconds).toString())

    @Test
    fun itemsRunNewestFirstWithTheStartAtTheTop() {
        val items = timelineItems(TimelineInput(listOf(message(1, peer, 0), message(2, 1, 30)), peer),
            ZoneOffset.UTC)

        assertEquals(TimelineItem.Start, items.last())
        assertTrue(items[items.size - 2] is TimelineItem.Divider)
        assertEquals(TimelineItem.Status(UiText.Resource(R.string.messages_status_sent), SendStatus.Sent,
            items.filterIsInstance<TimelineItem.Status>()
            .single().clientId), items.first())
        assertEquals(listOf(2L, 1L), items.filterIsInstance<TimelineItem.Message>().map { it.message.id })
    }

    @Test
    fun theStatusLineFollowsOnlyYourNewestMessage() {
        val seen = message(2, 1, 30).copy(status = DeliveryStatus.SEEN)
        val yours = timelineItems(TimelineInput(listOf(message(1, peer, 0), seen), peer), ZoneOffset.UTC)
        val theirs = timelineItems(TimelineInput(listOf(seen, message(3, peer, 60)), peer), ZoneOffset.UTC)

        assertEquals(UiText.Resource(R.string.messages_status_seen), (yours.first() as TimelineItem.Status).text)
        assertFalse(theirs.any { it is TimelineItem.Status })
    }

    @Test
    fun aPendingSendSaysWhereItStands() {
        val pending = PendingMessage.from(MessageDraft("Hello"))
        val bubble = pending.bubble(1, 1)
        val texts = listOf(SendStatus.Sending, SendStatus.Waiting, SendStatus.Failed).map { send ->
            val items = timelineItems(TimelineInput(listOf(bubble), peer, mapOf(bubble.rowKey() to send)),
                ZoneOffset.UTC)

            (items.first() as TimelineItem.Status).text
        }

        assertEquals(listOf(R.string.messages_status_sending, R.string.messages_status_waiting,
            R.string.messages_status_failed).map { UiText.Resource(it) }, texts)
    }

    @Test
    fun typingSitsBelowEverythingAndOlderPagesReplaceTheStart() {
        val items = timelineItems(TimelineInput(listOf(message(1, peer, 0)), peer, typing = true, hasOlder = true),
            ZoneOffset.UTC)

        assertEquals(TimelineItem.Typing, items.first())
        assertEquals(TimelineItem.Older, items.last())
    }

    @Test
    fun aNewClusterIsMarkedForItsWiderGap() {
        val items = timelineItems(TimelineInput(listOf(message(1, peer, 0), message(2, peer, 10),
            message(3, 1, 20)), peer), ZoneOffset.UTC).filterIsInstance<TimelineItem.Message>()

        assertEquals(listOf(true, false, true), items.map { it.newCluster })
    }
}
