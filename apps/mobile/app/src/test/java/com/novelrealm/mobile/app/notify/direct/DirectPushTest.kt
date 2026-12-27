package com.novelrealm.mobile.app.notify.direct

import com.novelrealm.client.model.PreviewResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DirectPushTest {
    private val payload = mapOf("payloadType" to "DIRECT_MESSAGE", "recipientId" to "128",
        "conversationId" to "4294967297", "messageId" to "91", "senderId" to "129",
        "senderName" to "Reader", "preview" to "Salut !")

    @Test
    fun aDirectNotificationPreservesItsGroupAndPrivatePreview() {
        assertEquals(DirectPush(4294967297, 91, 128, 129, "Reader", UiText.Raw("Salut !")),
            DirectPush.parse(payload, 128))
    }

    @Test
    fun theServerTextForAHiddenPreviewCarriesNoPreview() {
        val hidden = DirectPush.parse(payload + ("preview" to "Nouveau message"), 128)

        assertEquals(DirectPush(4294967297, 91, 128, 129, "Reader", null), hidden)
    }

    @Test
    fun explicitTextCanMatchTheLegacyPrivacyLabel() {
        val data = payload + mapOf("previewKind" to "TEXT", "preview" to "Nouveau message")

        assertEquals(UiText.Raw("Nouveau message"), DirectPush.parse(data, 128)?.preview)
    }

    @Test
    fun attachmentKindsChooseLocalWordsEvenWithoutALegacyPreview() {
        val attachments = mapOf(
            "GIF" to R.string.notification_direct_gif, "NOVEL" to R.string.notification_direct_novel,
            "CHAPTER" to R.string.notification_direct_chapter, "QUOTE" to R.string.notification_direct_quote,
            "POST" to R.string.notification_direct_post,
        )

        attachments.forEach { (kind, id) ->
            val push = DirectPush.parse(payload - "preview" + ("previewKind" to kind), 128)

            assertEquals(kind, UiText.Resource(id), requireNotNull(push).preview)
        }
    }

    @Test
    fun hiddenAndUnrecognizedKindsDiscardEvenNonemptyText() {
        assertNull(requireNotNull(DirectPush.parse(payload + ("previewKind" to "HIDDEN"), 128)).preview)
        assertNull(requireNotNull(DirectPush.parse(payload + ("previewKind" to "FUTURE"), 128)).preview)
    }

    @Test
    fun pushAndAlertUseTheSpoilerLabelOnlyForProtectedPreviews() {
        val data = payload + mapOf("previewKind" to "HIDDEN", "spoilerHidden" to "true")
        val label = UiText.Resource(R.string.ui_preview_spoiler_hidden)
        val alert = PreviewResponse(1, "Private", "HIDDEN", 2, spoilerHidden = true)

        assertEquals(label, DirectPush.parse(data, 128)?.preview)
        assertEquals(label, alert.directPreview())
        assertNull(alert.copy(spoilerHidden = false).directPreview())
        assertEquals(UiText.Resource(R.string.notification_dm_request_title),
            alert.copy(previewKind = "REQUEST").directPreview())
    }

    @Test
    fun staleAccountsAndMalformedTargetsAreDropped() {
        assertNull(DirectPush.parse(payload, 129))
        assertNull(DirectPush.parse(payload, null))
        assertNull(DirectPush.parse(payload + ("conversationId" to "-1"), 128))
        assertNull(DirectPush.parse(payload - "senderId", 128))
    }
}
