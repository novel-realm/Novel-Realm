package com.novelrealm.mobile.feature.messages.bubble

import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessagePostResponse
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.designsystem.shape.NrClusterPosition
import com.novelrealm.mobile.core.ui.date.LocalDay
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.feature.messages.conversation.ConversationNavigation
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class BubbleBodyTest {
    private val peer = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Reader")
    private val post = MessagePostResponse(author = null, available = true, bookTitle = "Book", excerpt = "The ending",
        postId = 42, spoiler = true, spoilerHidden = false, thumbnailUrl = null)
    private val message = PendingMessage.from(MessageDraft("")).bubble(1, peer.id).copy(id = 9, post = post)
    private val bubble = BubbleItem(message, false, NrClusterPosition.Single, peer, true,
        LocalDay(LocalDate.of(2026, 12, 19), ZoneOffset.UTC))
    private val opened = mutableListOf<Pair<Long, Boolean>>()
    private val nav = ConversationNavigation({}, {}, {}, {}, {}, { _, _, _ -> }, { _, _ -> },
        onPost = { id, revealed -> opened += id to revealed })
    private val events = BubbleEvents({}, nav, ReactionPalette(), {}, {}, {})

    @Test
    fun aSharedPostRevealedInTheConversationOpensItsPageRevealed() {
        tapMessage(bubble.copy(revealed = true), events)
        tapMessage(bubble.copy(message = message.copy(post = post.copy(spoiler = false))), events)

        assertEquals(listOf(42L to true, 42L to false), opened)
    }
}
