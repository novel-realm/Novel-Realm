package com.novelrealm.mobile.app.notify.direct

import com.novelrealm.client.model.PreviewResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText

internal data class DirectPush(val conversationId: Long, val messageId: Long, val recipientId: Long,
    val senderId: Long, val sender: String?, val preview: UiText?) {
    companion object {
        fun parse(data: Map<String, String>, account: Long?): DirectPush? {
            fun id(key: String) = data[key]?.toLongOrNull()?.takeIf { it > 0 }

            val conversation = id("conversationId")
            val message = id("messageId")
            val sender = id("senderId")
            val recipient = id("recipientId")?.takeIf { it == account && data["payloadType"] == "DIRECT_MESSAGE" } ?:
                return null
            return if (conversation != null && message != null && sender != null) {
                DirectPush(conversation, message, recipient, sender,
                    data["senderName"]?.takeIf(String::isNotBlank),
                    directPreview(data["previewKind"], data["preview"], data["spoilerHidden"].toBoolean()))
            } else null
        }
    }
}

internal fun PreviewResponse.directPreview() = directPreview(previewKind, preview, spoilerHidden)

private fun directPreview(kind: String?, text: String?, hidden: Boolean): UiText? = when {
    kind == "REQUEST" -> UiText.Resource(R.string.notification_dm_request_title)
    hidden -> UiText.Resource(R.string.ui_preview_spoiler_hidden)
    else -> directWords(kind, text)
}

private fun directWords(kind: String?, text: String?): UiText? = when (kind) {
    "TEXT" -> text?.takeIf(String::isNotBlank)?.let(UiText::Raw)
    "GIF" -> UiText.Resource(R.string.notification_direct_gif)
    "NOVEL" -> UiText.Resource(R.string.notification_direct_novel)
    "CHAPTER" -> UiText.Resource(R.string.notification_direct_chapter)
    "QUOTE" -> UiText.Resource(R.string.notification_direct_quote)
    "POST" -> UiText.Resource(R.string.notification_direct_post)
    null -> text?.takeIf { it.isNotBlank() && it != HIDDEN_PREVIEW }?.let(UiText::Raw)
    "HIDDEN" -> null
    else -> null
}

/** Older payloads signal privacy with this literal in the preview itself. */
private const val HIDDEN_PREVIEW = "Nouveau message"
