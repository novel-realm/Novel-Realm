package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.client.model.DirectMentionResponse
import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.ReplyResponse
import com.novelrealm.mobile.feature.messages.preview.messageExcerpt
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageDraftTest {
    @Test
    fun unicodeLimitCountsEachSupplementaryCharacterOnce() {
        val text = String(Character.toChars(0x1F642)).repeat(MESSAGE_LIMIT)
        assertTrue(MessageDraft(text).valid)
        assertFalse(MessageDraft(text + "x").valid)
        assertFalse(MessageDraft("  ").valid)
    }

    @Test
    fun aTruncatedMessagePreviewKeepsTheLastEmojiWhole() {
        val prefix = "a".repeat(71)
        val emoji = String(Character.toChars(0x1F642))

        assertEquals(prefix + emoji + "…", (prefix + emoji + "!").messageExcerpt())
    }

    @Test
    fun retryRetainsTheKeyReplyAndOnlyMentionsStillInTheText() {
        val target = ReplyResponse("Hi", 41, MessageKind.TEXT, false, 2)
        val draft = MessageDraft("@Aline !", reply = target, mentions = listOf(
            DirectMentionResponse(avatarUrl = null, id = 2, pseudo = "Aline"),
            DirectMentionResponse(avatarUrl = null, id = 3, pseudo = "Alice")))
        val entry = PendingMessage.from(draft)
        val retry = entry.copy(failed = true)

        assertEquals(entry.draft.request(entry.clientId), retry.draft.request(retry.clientId))
        assertEquals(41L, retry.draft.request(retry.clientId).replyToId)
        assertEquals(listOf(2L), retry.draft.request(retry.clientId).mentionedUserIds)
    }

    @Test
    fun aMemberRenamedSinceIsStillMentionedByTheNameTheTextHas() {
        val renamed = DirectMentionResponse(avatarUrl = null, handle = "Aline", id = 2, pseudo = "Marcus")
        val draft = MessageDraft("Ask @Aline first", mentions = listOf(renamed), editingId = 41)

        assertEquals(listOf(2L), draft.request(UUID.randomUUID()).mentionedUserIds)
    }

    @Test
    fun aSharedQuoteSendsItsIdWithTheNoteAndMentions() {
        val card = MessageShareResponse(0, 17, 1, null, null, 5, null, "Book", 42, "Private passage", false, false)
        val request = MessageDraft("Read @Aline", MessageKind.QUOTE, share = card,
            mentions = listOf(DirectMentionResponse(avatarUrl = null, id = 2, pseudo = "Aline")))
            .request(UUID.randomUUID())

        assertEquals(42L, request.objectId)
        assertEquals("Read @Aline", request.text)
        assertNull(request.gifUrl)
        assertEquals(listOf(2L), request.mentionedUserIds)
    }

    @Test
    fun aGifSendsWhatThePickerKnewOfItSoThatThePeerCanSaveIt() {
        val gif = GifResponse(height = 160, id = "happy-cat", previewUrl = "https://klipy/cat.jpg",
            url = "https://klipy/cat.gif", width = 220)
        val request = MessageDraft(kind = MessageKind.GIF, gif = gif).request(UUID.randomUUID())

        assertEquals("https://klipy/cat.gif", request.gifUrl)
        assertEquals("https://klipy/cat.jpg", request.gifPreviewUrl)
        assertEquals("happy-cat", request.gifId)
        assertEquals(220 to 160, request.gifWidth to request.gifHeight)
    }

    @Test
    fun aMarkedNoteAndItsAttachmentSurviveFailureAndRetryTogether() {
        val card = MessageShareResponse(null, null, null, null, null, 5, null, "Book", null, null, false, false)
        val mention = DirectMentionResponse(avatarUrl = null, id = 2, pseudo = "Aline")
        val draft = MessageDraft("Lis @Aline", MessageKind.NOVEL, share = card, mentions = listOf(mention),
            spoiler = true)
        val entry = PendingMessage.from(draft)
        val retry = entry.refused().sending()
        val request = retry.draft.request(retry.clientId)

        assertEquals(draft.request(entry.clientId), request)
        assertEquals(true, request.spoiler)
        assertEquals(5L, request.objectId)
        assertEquals(listOf(2L), request.mentionedUserIds)
        assertEquals("Lis @Aline", request.text)
        assertEquals(true, retry.bubble(1, 2).spoiler)
        assertEquals(true, draft.withoutAttachment().spoiler)
    }
}
