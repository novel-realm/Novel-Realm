package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMentionResponse
import com.novelrealm.client.model.DirectMessageRequest
import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessagePostResponse
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.ReplyResponse
import com.novelrealm.mobile.core.ui.mention.asWritten
import com.novelrealm.mobile.core.ui.mention.findMentionSpans
import java.util.UUID
import kotlinx.serialization.Serializable

internal const val MESSAGE_LIMIT = 2000
internal const val MENTION_LIMIT = 5

@Serializable
internal data class MessageDraft(
    val text: String = "",
    val kind: MessageKind = MessageKind.TEXT,
    val gif: GifResponse? = null,
    val share: MessageShareResponse? = null,
    val post: MessagePostResponse? = null,
    val reply: ReplyResponse? = null,
    val editingId: Long? = null,
    val mentions: List<DirectMentionResponse> = emptyList(),
) {
    val valid get() = (kind != MessageKind.TEXT || text.isNotBlank()) && text.codePointCount(0,
        text.length) <= MESSAGE_LIMIT
    val attached get() = kind != MessageKind.TEXT

    /** True when another draft may take the field without losing anything. */
    val blank get() = text.isBlank() && !attached && reply == null && editingId == null
    val mentionedIds get() = findMentionSpans(text, mentions.map { it.asWritten() })
        .map { it.userId }.distinct()

    /** The messages this draft sends: an attachment with text goes as the card, then the text. */
    fun split(): List<MessageDraft> {
        if (!attached || text.isBlank()) return listOf(if (attached) copy(text = "", mentions = emptyList()) else this)

        return listOf(copy(text = "", mentions = emptyList()), MessageDraft(text = text, mentions = mentions))
    }

    /** « × » drops the reply, then the attachment. */
    fun cancelled(): MessageDraft = if (reply != null) copy(reply = null)
        else MessageDraft(text = text, mentions = mentions)

    fun withoutProfile(member: DirectMemberResponse): MessageDraft = copy(
        mentions = mentions.filterNot { it.id == member.id },
        post = post?.let { if (it.author?.id == member.id) it.copy(author = member) else it },
    )

    fun request(clientId: UUID): DirectMessageRequest {
        val objectId = when (kind) {
            MessageKind.NOVEL -> share?.novelId
            MessageKind.CHAPTER -> share?.chapterId
            MessageKind.QUOTE -> share?.quoteId
            MessageKind.POST -> post?.postId
            else -> null
        }

        return DirectMessageRequest(clientId, kind, gifUrl = gif?.url, gifPreviewUrl = gif?.previewUrl,
            gifId = gif?.id?.takeIf { it.isNotBlank() }, gifWidth = gif?.width, gifHeight = gif?.height,
            mentionedUserIds = mentionedIds.takeIf { kind == MessageKind.TEXT && it.isNotEmpty() },
            objectId = objectId, replyToId = reply?.id, text = text.trim().takeIf { kind == MessageKind.TEXT })
    }
}
