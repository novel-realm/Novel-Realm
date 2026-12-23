package com.novelrealm.mobile.feature.messages.preview

import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessagePostResponse
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.designsystem.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MessagePreviewTest {
    private val peer = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux")
    private val text = PendingMessage.from(MessageDraft("Tu as lu\n\nle  dernier ?")).bubble(1, 2)
    private val chat = DirectConversationResponse(archived = false, id = 1, lastMessage = text,
        member = peer, muted = false, pinned = false,
        status = ConversationStatus.ACTIVE, unreadCount = 0)
    private val book =
        MessageShareResponse(null, 3, 12, null, null, 5, null, "Le Nom du vent", null, null, false, false)

    @Test
    fun aSharedPostNamesItsAuthorOrSaysItIsGone() {
        val post = MessagePostResponse(postId = 9, available = true, author = peer, excerpt = "Relu",
            thumbnailUrl = null, bookTitle = null, spoilerHidden = false, spoiler = false)
        val shared = text.copy(kind = MessageKind.POST, post = post)

        assertEquals(UiText.Resource(R.string.messages_preview_post_by, listOf("Margaux")), shared.preview())
        assertEquals(UiText.Resource(R.string.messages_share_post_unavailable_message),
            shared.copy(post = post.copy(available = false)).preview())
    }

    @Test
    fun eachKindOfMessageReadsOnOneLine() {
        assertEquals(UiText.Raw("Tu as lu\n\nle  dernier ?"), text.preview())
        assertEquals("Tu as lu le dernier ?", text.text.orEmpty().messageExcerpt())
        assertEquals(UiText.Resource(R.string.messages_bubble_removed_message), text.copy(removed = true).preview())
        assertEquals(UiText.Resource(R.string.messages_preview_gif_label), text.copy(kind = MessageKind.GIF).preview())
        assertEquals(UiText.Resource(R.string.messages_preview_novel_title, listOf("Le Nom du vent")),
            text.copy(kind = MessageKind.NOVEL, share = book).preview())
        assertEquals(UiText.Resource(R.string.messages_preview_numbered_chapter_title,
            listOf(12, "Le Nom du vent")), text.copy(kind = MessageKind.CHAPTER, share = book).preview())
        assertEquals(UiText.Resource(R.string.messages_preview_quote_title, listOf("Le Nom du vent")),
            text.copy(kind = MessageKind.QUOTE, share = book).preview())
        assertEquals(UiText.Resource(R.string.messages_preview_spoiler_hidden), text.copy(kind = MessageKind.QUOTE,
            share = book.copy(spoilerHidden = true)).preview())
    }

    @Test
    fun yourLastMessageSaysVousAndAWaitingRequestSaysSo() {
        val body = UiText.Raw("Tu as lu\n\nle  dernier ?")
        val own = UiText.Resource(R.string.messages_preview_own_message_line,
            listOf(UiText.Resource(R.string.messages_bubble_you_label), body))

        assertEquals(listOf(body), chat.previewLine())
        assertEquals(listOf(own), chat.copy(lastMessage = text.copy(senderId = 1)).previewLine())
        assertEquals(listOf(UiText.Resource(R.string.messages_preview_request_sent), own),
            chat.copy(lastMessage = text.copy(senderId = 1), status = ConversationStatus.OUTGOING_REQUEST)
                .previewLine())
        assertEquals(listOf(UiText.Resource(R.string.messages_preview_request_sent)), chat.copy(lastMessage = null,
            status = ConversationStatus.OUTGOING_REQUEST).previewLine())
        assertEquals(emptyList<UiText>(), chat.copy(lastMessage = null).previewLine())
    }

    @Test
    fun aRequestNoLongerWaitsOnceItsConversationIsClosed() {
        val waiting = chat.copy(status = ConversationStatus.OUTGOING_REQUEST)

        assertEquals(listOf(text.preview()), waiting.copy(closed = true).previewLine())
        assertEquals(listOf(text.preview()), waiting.copy(member = peer.copy(deleted = true)).previewLine())
    }

    @Test
    fun aSharedNovelIsNamedByItsTitleUnlessItIsHidden() {
        val shared = text.copy(kind = MessageKind.CHAPTER, share = book)

        assertEquals("Le Nom du vent", chat.copy(lastMessage = shared).sharedTitle())
        assertEquals(UiText.Resource(R.string.messages_preview_own_prefix),
            chat.copy(lastMessage = shared.copy(senderId = 1)).ownPrefix())
        assertNull(chat.copy(lastMessage = shared).ownPrefix())
        assertNull(chat.copy(lastMessage = shared.copy(share = book.copy(spoilerHidden = true))).sharedTitle())
        assertNull(chat.copy(lastMessage = shared.copy(removed = true)).sharedTitle())
        assertNull(chat.sharedTitle())
    }
}
