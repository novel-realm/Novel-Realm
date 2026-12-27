package com.novelrealm.mobile.feature.messages.preview

import com.novelrealm.client.model.ChapterRefResponse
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
    fun aSharedPostDistinguishesADeletedAuthorFromAnUnavailablePost() {
        val post = MessagePostResponse(postId = 9, available = true, author = peer, excerpt = "Relu",
            thumbnailUrl = null, bookTitle = null, spoilerHidden = false, spoiler = false)
        val shared = text.copy(text = null, kind = MessageKind.POST, post = post)

        assertEquals(UiText.Resource(R.string.messages_preview_post_by, listOf("Margaux")), shared.preview())
        assertEquals(UiText.Resource(R.string.messages_preview_post_by,
            listOf(UiText.Resource(R.string.common_deleted_account_label))),
            shared.copy(post = post.copy(author = peer.copy(deleted = true))).preview())
        assertEquals(UiText.Resource(R.string.messages_share_post_unavailable_message),
            shared.copy(post = post.copy(available = false)).preview())
    }

    @Test
    fun markedSharesAndPostsHaveNoMailboxPreviewForTheRecipient() {
        val hidden = UiText.Resource(R.string.ui_preview_spoiler_hidden)
        val marked = text.copy(text = null, kind = MessageKind.QUOTE, share = book.copy(spoiler = true))
        val shared = MessagePostResponse(postId = 9, available = true, author = peer, excerpt = "The secret",
            thumbnailUrl = null, bookTitle = null, spoilerHidden = false, spoiler = true)
        val post = text.copy(text = null, kind = MessageKind.POST, post = shared)

        assertEquals(listOf(hidden), chat.copy(lastMessage = marked).previewLine())
        assertNull(chat.copy(lastMessage = marked).sharedTitle())
        assertEquals("Le Nom du vent", chat.copy(lastMessage = marked.copy(senderId = 1)).sharedTitle())
        assertEquals(listOf(hidden), chat.copy(lastMessage = post).previewLine())
        assertEquals(hidden, post.copy(post = shared.copy(spoiler = false, spoilerHidden = true)).preview())
    }

    @Test
    fun markedTextGifsAndAttachmentsHideTheirNotesAndMentionLinks() {
        val hidden = UiText.Resource(R.string.ui_preview_spoiler_hidden)
        val chapter = text.copy(kind = MessageKind.CHAPTER, share = book)
        val marked = chapter.copy(spoiler = true)

        assertEquals(UiText.Raw(text.text.orEmpty()), chapter.preview())
        assertNull(chat.copy(lastMessage = chapter).sharedTitle())
        assertEquals(listOf(hidden), chat.copy(lastMessage = marked).previewLine())
        assertEquals(hidden, text.copy(spoiler = true).preview())
        assertEquals(hidden, text.copy(kind = MessageKind.GIF, spoiler = true).preview())
        assertEquals(hidden, text.copy(kind = MessageKind.POST, spoilerHidden = true).preview())
    }

    @Test
    fun aChapterIsAnnouncedWithItsCurrentSourceNumberEvenWhenItsPositionDiffers() {
        val ref = ChapterRefResponse("/chapter", 3, "3.50".toBigDecimal(), 12, "Interlude")
        val share = book.copy(chapterRef = ref)
        val message = text.copy(text = null, kind = MessageKind.CHAPTER, share = share)
        val decimal = UiText.Resource(R.string.ui_chapter_decimal_label, listOf("3", "5"))
        val label = UiText.Resource(R.string.ui_chapter_title_label, listOf(
            UiText.Resource(R.string.common_chapter_number, listOf(decimal)), book.novelTitle))
        val unnumbered = UiText.Resource(R.string.ui_chapter_title_label, listOf(
            UiText.Resource(R.string.common_chapter_label), book.novelTitle))

        assertEquals(label, message.preview())
        assertEquals(listOf(label), chat.copy(lastMessage = message).previewLine())
        assertEquals(unnumbered, message.copy(share = share.copy(chapterRef = ref.copy(number = null))).preview())
        assertEquals(unnumbered, message.copy(share = book.copy(chapterUnnumbered = true)).preview())
    }

    @Test
    fun eachKindOfMessageReadsOnOneLine() {
        assertEquals(UiText.Raw("Tu as lu\n\nle  dernier ?"), text.preview())
        assertEquals("Tu as lu le dernier ?", text.text.orEmpty().messageExcerpt())
        assertEquals(UiText.Resource(R.string.messages_bubble_removed_message), text.copy(removed = true).preview())
        assertEquals(UiText.Resource(R.string.messages_preview_gif_label),
            text.copy(text = null, kind = MessageKind.GIF).preview())
        assertEquals(UiText.Resource(R.string.messages_preview_novel_title, listOf("Le Nom du vent")),
            text.copy(text = null, kind = MessageKind.NOVEL, share = book).preview())
        assertEquals(UiText.Resource(R.string.ui_chapter_title_label, listOf(
            UiText.Resource(R.string.common_chapter_number, listOf("12")), "Le Nom du vent")),
            text.copy(text = null, kind = MessageKind.CHAPTER, share = book).preview())
        assertEquals(UiText.Resource(R.string.messages_preview_quote_title, listOf("Le Nom du vent")),
            text.copy(text = null, kind = MessageKind.QUOTE, share = book).preview())
        assertEquals(UiText.Resource(R.string.ui_preview_spoiler_hidden),
            text.copy(text = null, kind = MessageKind.QUOTE, share = book.copy(spoilerHidden = true)).preview())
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
        val shared = text.copy(text = null, kind = MessageKind.CHAPTER, share = book)

        assertEquals("Le Nom du vent", chat.copy(lastMessage = shared).sharedTitle())
        assertEquals(UiText.Resource(R.string.messages_preview_own_prefix),
            chat.copy(lastMessage = shared.copy(senderId = 1)).ownPrefix())
        assertNull(chat.copy(lastMessage = shared).ownPrefix())
        assertNull(chat.copy(lastMessage = shared.copy(share = book.copy(spoilerHidden = true))).sharedTitle())
        assertNull(chat.copy(lastMessage = shared.copy(removed = true)).sharedTitle())
        assertNull(chat.sharedTitle())
    }
}
