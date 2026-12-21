package com.novelrealm.mobile.feature.messages.bubble

import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.shape.NrClusterPosition
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.date.LocalDay
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.ConversationNavigation
import com.novelrealm.mobile.feature.messages.draft.MessageDraft
import com.novelrealm.mobile.feature.messages.draft.PendingMessage
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BubbleCopyTest {
    private val quote = MessageShareResponse(0, 17, 1, null, null, 5, null, "Book", null, "Private passage",
        spoiler = true, spoilerHidden = false)
    private val peer = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Reader")
    private val message = PendingMessage.from(MessageDraft(kind = MessageKind.QUOTE, share = quote))
        .bubble(1, peer.id).copy(id = 9)
    private val bubble = BubbleItem(message, false, NrClusterPosition.Single, peer, true,
        LocalDay(LocalDate.of(2026, 12, 19), ZoneOffset.UTC))
    private val copied = mutableListOf<String>()
    private val sent = mutableListOf<ConversationAction>()
    private val nav = ConversationNavigation({}, {}, {}, {}, {}, { _, _, _ -> }, { _, _ -> })
    private val events = BubbleEvents({ sent += it }, nav, ReactionPalette(), {}, {}, { copied += it })
    private val labels = BubbleCopy(mapOf(
        R.string.messages_bubble_remove_for_me_label to "Remove",
        R.string.messages_bubble_reply_label to "Reply",
        R.string.messages_bubble_copy_label to "Copy",
        R.string.messages_bubble_edit_label to "Edit",
        R.string.messages_bubble_remove_for_everyone_label to "Unsend",
        R.string.messages_bubble_report_label to "Report",
        R.string.messages_bubble_react_label to "React",
    ))

    @Test
    fun neitherMenuOffersCopyBeforeTheMarkedQuoteIsShown() {
        assertEquals(NrVeilReason.Marked, bubble.veil)
        assertFalse(bubbleActions(bubble, events, labels).any { it.label == "Copy" })
        assertFalse(accessibilityActions(bubble, events, labels).any { it.label == "Copy" })

        var shown = bubble
        bubble.reveal(events) { shown = bubble.copy(revealed = true) }

        assertTrue(sent.isEmpty())
        assertNull(shown.veil)
        bubbleActions(shown, events, labels).single { it.label == "Copy" }.onClick()
        accessibilityActions(shown, events, labels).single { it.label == "Copy" }.action()
        assertEquals(listOf(quote.quoteText, quote.quoteText), copied)
    }

    @Test
    fun oneRevealOpensBothVeilsButCopyWaitsForTheServer() {
        val hidden = message.copy(share = quote.copy(quoteText = null, spoilerHidden = true))
        var shown = bubble.copy(message = hidden)

        shown.reveal(events) { shown = shown.copy(revealed = true) }

        assertEquals(listOf(ConversationAction.Reveal(message.id)), sent)
        assertEquals(NrVeilReason.Beyond, shown.veil)
        assertFalse(bubbleActions(shown, events, labels).any { it.label == "Copy" })
        shown = shown.copy(message = message)
        assertNull(shown.veil)
        assertTrue(accessibilityActions(shown, events, labels).any { it.label == "Copy" })
    }

    @Test
    fun aConversationClosedByTheOtherMemberKeepsOnlyTheReportAndTheRemovalForOneself() {
        val received = bubble.copy(canReply = false, canUnsend = false)

        assertEquals(listOf("Remove", "Report"), bubbleActions(received, events, labels).map { it.label })
        assertEquals(listOf("Remove", "Report"), accessibilityActions(received, events, labels).map { it.label })
        assertEquals(listOf("Copy", "Remove"),
            bubbleActions(received.copy(mine = true), events, labels).map { it.label })
    }

    @Test
    fun aDeletedAccountLeavesTheRemovalForEveryone() {
        val own = bubble.copy(mine = true, canReply = false)

        assertEquals(listOf("Copy", "Unsend", "Remove"), bubbleActions(own, events, labels).map { it.label })
    }

    @Test
    fun anOrdinaryQuoteAndTheSendersOwnQuoteCanBeCopiedAtOnce() {
        val ordinary = bubble.copy(message = message.copy(share = quote.copy(spoiler = false)))
        val own = bubble.copy(mine = true)

        bubbleActions(ordinary, events, labels).single { it.label == "Copy" }.onClick()
        bubbleActions(own, events, labels).single { it.label == "Copy" }.onClick()

        assertEquals(listOf(quote.quoteText, quote.quoteText), copied)
        assertTrue(sent.isEmpty())
    }
}
