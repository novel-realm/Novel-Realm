package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMentionResponse
import com.novelrealm.client.model.DirectMessageRequest
import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessagePostResponse
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.ReplyResponse
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.messagecache.withoutProfile
import com.novelrealm.mobile.core.ui.mention.asWritten
import com.novelrealm.mobile.core.ui.mention.findMentionSpans
import java.util.UUID
import kotlinx.serialization.Serializable

internal const val MESSAGE_LIMIT = 2000
internal const val MENTION_LIMIT = 5

@Serializable
internal data class DraftBook(val novelId: Long, val chapterId: Long?, val number: Double?)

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
    val spoiler: Boolean = false,
    val book: DraftBook? = null,
    val print: CardPrint? = null,
    val quoteMessageId: Long? = null,
) {
    val ownQuoteId get() = share?.quoteId?.takeIf {
        kind == MessageKind.QUOTE && share.quotePostId == null && quoteMessageId == null
    }

    val valid get() = (kind != MessageKind.TEXT || text.isNotBlank()) && text.codePointCount(0,
        text.length) <= MESSAGE_LIMIT
    val attached get() = kind != MessageKind.TEXT

    /** True when another draft may take the field without losing anything. */
    val blank get() = text.isBlank() && !attached && reply == null && editingId == null
    val mentionedIds get() = findMentionSpans(text, mentions.map { it.asWritten() })
        .map { it.userId }.distinct()

    fun withoutAttachment() = MessageDraft(text = text, mentions = mentions, spoiler = spoiler, reply = reply)

    fun withoutProfile(member: DirectMemberResponse): MessageDraft = copy(
        mentions = mentions.filterNot { it.id == member.id },
        post = post?.withoutProfile(member),
    )

    fun request(clientId: UUID): DirectMessageRequest {
        val objectId = when (kind) {
            MessageKind.NOVEL -> share?.novelId
            MessageKind.CHAPTER -> share?.chapterId
            MessageKind.QUOTE -> ownQuoteId
            MessageKind.POST -> post?.postId
            else -> null
        }

        return DirectMessageRequest(clientId, kind, gifUrl = gif?.url, gifPreviewUrl = gif?.previewUrl,
            gifId = gif?.id?.takeIf { it.isNotBlank() }, gifWidth = gif?.width, gifHeight = gif?.height,
            mentionedUserIds = mentionedIds.takeIf { it.isNotEmpty() },
            quotePostId = share?.quotePostId.takeIf { kind == MessageKind.QUOTE },
            quoteMessageId = quoteMessageId,
            printId = if (ownQuoteId != null) print?.id ?: share?.print?.id else null,
            objectId = objectId, replyToId = reply?.id, text = text.trim().ifBlank { null }, spoiler = spoiler)
    }
}
