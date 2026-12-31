package com.novelrealm.mobile.feature.messages.bubble

import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.designsystem.shape.NrClusterPosition
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.date.LocalDay
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.testNavigation
import com.novelrealm.mobile.feature.messages.thread.SendStatus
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
    private val events = BubbleEvents({ sent += it }, testNavigation, {}, {}, { copied += it })
    private val labels = BubbleCopy(mapOf(
        R.string.messages_bubble_remove_for_me_label to "Remove",
        R.string.messages_bubble_reply_label to "Reply",
        R.string.messages_bubble_copy_label to "Copy",
        R.string.messages_bubble_edit_label to "Edit",
        R.string.messages_bubble_remove_for_everyone_label to "Unsend",
        R.string.messages_bubble_report_label to "Report",
        R.string.messages_bubble_react_label to "React",
        R.string.common_retry to "Retry",
        R.string.common_delete to "Delete",
    ))

    @Test
    fun oldSharesAndOutgoingRequestsCanBeEditedWithoutEnablingReplies() {
        val own = bubble.copy(mine = true, message = message.copy(createdAt = "2000-01-01T00:00:00Z"))
        val pending = own.copy(canReply = false, outgoing = true)

        assertTrue(bubbleActions(own, events, labels).any { it.label == "Edit" })
        assertTrue(bubbleActions(pending, events, labels).any { it.label == "Edit" })
        assertFalse(pending.replyable)
        assertFalse(own.copy(message = message.copy(removed = true)).editable)
        assertFalse(own.copy(message = message.copy(id = 0)).editable)
        assertFalse(bubble.editable)
    }

    @Test
    fun neitherMenuOffersCopyBeforeTheMarkedQuoteIsShown() {
        assertEquals(NrVeilReason.Marked, bubble.veil)
        assertFalse(bubbleActions(bubble, events, labels).any { it.label == "Copy" })
        assertFalse(accessibilityActions(bubble, events, labels).any { it.label == "Copy" })

        val shown = bubble.copy(revealed = true)
        assertNull(shown.veil)
        bubbleActions(shown, events, labels).single { it.label == "Copy" }.onClick()
        accessibilityActions(shown, events, labels).single { it.label == "Copy" }.action()
        assertEquals(listOf(quote.quoteText, quote.quoteText), copied)
    }

    @Test
    fun aMarkedTextKnownOnlyByItsPreviewNeedsTheServerButHasNoReadingProgress() {
        val preview = message.copy(kind = MessageKind.TEXT, share = null, spoiler = true, spoilerHidden = true)
        val cached = bubble.copy(message = preview)

        assertEquals(NrVeilReason.Marked, cached.veil)
        assertEquals(NrVeilReason.Marked, cached.copy(revealed = true).veil)
        assertNull(cached.copy(message = preview.copy(spoilerHidden = false, text = "Open"), revealed = true).veil)
    }

    @Test
    fun oneRevealOpensBothVeilsButCopyWaitsForTheServer() {
        val hidden = message.copy(share = quote.copy(quoteText = null, spoilerHidden = true))
        var shown = bubble.copy(message = hidden, revealed = true)

        assertEquals(NrVeilReason.Beyond, shown.veil)
        assertFalse(bubbleActions(shown, events, labels).any { it.label == "Copy" })
        shown = shown.copy(message = message)
        assertNull(shown.veil)
        assertTrue(accessibilityActions(shown, events, labels).any { it.label == "Copy" })
    }

    @Test
    fun aConversationClosedByTheOtherMemberKeepsOnlyTheReportAndTheRemovalForOneself() {
        val received = bubble.copy(canReply = false, canUnsend = false, canReact = false)

        assertEquals(listOf("Remove", "Report"), bubbleActions(received, events, labels).map { it.label })
        assertEquals(listOf("Remove", "Report"), accessibilityActions(received, events, labels).map { it.label })
        assertEquals(listOf("Copy", "Remove"),
            bubbleActions(received.copy(mine = true), events, labels).map { it.label })
    }

    @Test
    fun aMemberWhoTakesNoMoreMessagesStillTakesAReaction() {
        val received = bubble.copy(canReply = false, canReact = true)

        assertTrue(received.reactable)
        assertEquals(listOf("Remove", "Report", "React"),
            accessibilityActions(received, events, labels).map { it.label })
        assertEquals(listOf("Remove", "Report"), bubbleActions(received, events, labels).map { it.label })
        assertFalse(received.copy(message = message.copy(removed = true)).reactable)
    }

    @Test
    fun aRefusedMessageOffersTheWaysOutOfTheRefusalAndNothingTheServerCouldNotDo() {
        val key = checkNotNull(message.clientId)
        val refused = bubble.copy(message = message.copy(id = 0), mine = true, send = SendStatus.Failed,
            canRework = true)
        val offered = accessibilityActions(refused, events, labels)

        assertTrue(refused.hasMenu)
        assertEquals(listOf("Retry", "Edit", "Copy", "Delete"), offered.map { it.label })
        assertEquals(offered.map { it.label }, bubbleActions(refused, events, labels).map { it.label })
        offered.filterNot { it.label == "Copy" }.forEach { it.action() }
        assertEquals(listOf(ConversationAction.Retry(key), ConversationAction.Rework(key),
            ConversationAction.Discard(key)), sent)

        val closed = refused.copy(canRetry = false, canRework = false)
        assertEquals(listOf("Copy", "Delete"), bubbleActions(closed, events, labels).map { it.label })
    }

    @Test
    fun copyingAPrintWithoutALiveQuoteStillUsesOnlyThePrintedWords() {
        val print = CardPrint(recipe = CardRecipe(words = CardText(CardRange(0, 5), "Wait. Now.")))
        val shown = bubble.copy(print = print, revealed = true)

        bubbleActions(shown, events, labels).single { it.label == "Copy" }.onClick()

        assertEquals(listOf("Wait."), copied)
    }

    @Test
    fun copyingAFailedQuoteKeepsTheExcerptAndItsNote() {
        val failed = bubble.copy(message = message.copy(id = 0, text = "Keep this"), mine = true,
            send = SendStatus.Failed)

        bubbleActions(failed, events, labels).single { it.label == "Copy" }.onClick()

        assertEquals(listOf("Private passage\nKeep this"), copied)
    }

    @Test
    fun aWaitingMessageCanBeCorrectedCopiedOrDeletedUntilItLeaves() {
        val waiting = bubble.copy(message = message.copy(id = 0), mine = true, send = SendStatus.Waiting,
            canRework = true)
        val leaving = waiting.copy(send = SendStatus.Sending)

        assertTrue(waiting.hasMenu)
        assertEquals(listOf("Edit", "Copy", "Delete"), bubbleActions(waiting, events, labels).map { it.label })
        assertEquals(listOf("Edit", "Copy", "Delete"), accessibilityActions(waiting, events, labels).map { it.label })
        assertFalse(leaving.hasMenu)
        assertEquals(listOf("Copy"), accessibilityActions(leaving, events, labels).map { it.label })
    }

    @Test
    fun aReceivedRequestIsAnsweredRatherThanErasedForOneself() {
        val request = bubble.copy(canReply = false, canHide = false)

        assertEquals(listOf("Report"), bubbleActions(request, events, labels).map { it.label })
        assertTrue(bubbleActions(request.copy(message = message.copy(removed = true)), events, labels).isEmpty())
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
