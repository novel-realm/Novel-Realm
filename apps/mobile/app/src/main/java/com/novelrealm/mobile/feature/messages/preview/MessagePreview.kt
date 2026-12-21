package com.novelrealm.mobile.feature.messages.preview

import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessagePostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messagecache.readOnly
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity

private const val PREVIEW_LENGTH = 72
private val Blanks = Regex("\\s+")

internal fun DirectMemberResponse.avatar() = AvatarIdentity.of(id, pseudo, avatarUrl, deleted)

/** One line of a message: its blanks folded, cut at [PREVIEW_LENGTH] code points with an ellipsis. */
internal fun String.messageExcerpt(): String {
    val line = replace(Blanks, " ").trim()

    if (line.codePointCount(0, line.length) <= PREVIEW_LENGTH) return line

    return line.substring(0, line.offsetByCodePoints(0, PREVIEW_LENGTH)) + "…"
}

/** What a message says on one line, without who sent it. */
internal fun DirectMessageResponse.preview(): UiText {
    val title = share?.novelTitle

    return when {
        removed -> UiText.Resource(R.string.messages_bubble_removed_message)
        share?.spoilerHidden == true -> UiText.Resource(R.string.messages_preview_spoiler_hidden)
        kind == MessageKind.GIF -> UiText.Resource(R.string.messages_preview_gif_label)
        kind == MessageKind.NOVEL -> title?.let { UiText.Resource(R.string.messages_preview_novel_title, listOf(it)) }
            ?: UiText.Resource(R.string.messages_share_novel_label)
        kind == MessageKind.CHAPTER -> chapterPreview(title)
        kind == MessageKind.QUOTE -> title?.let { UiText.Resource(R.string.messages_preview_quote_title, listOf(it)) }
            ?: UiText.Resource(R.string.messages_preview_quote_label)
        kind == MessageKind.POST -> post?.postPreview() ?: UiText.Resource(R.string.messages_preview_post_label)
        else -> UiText.Raw(text.orEmpty())
    }
}

private fun DirectMessageResponse.chapterPreview(title: String?): UiText {
    val number = share?.chapterNumber

    return when {
        number != null && title != null -> UiText.Resource(R.string.messages_preview_numbered_chapter_title,
            listOf(number, title))
        number != null -> UiText.Resource(R.string.messages_share_chapter_number_label, listOf(number))
        title != null -> UiText.Resource(R.string.messages_preview_chapter_title, listOf(title))
        else -> UiText.Resource(R.string.messages_preview_chapter_label)
    }
}

/** A shared post names its author, or says it is unavailable. */
private fun MessagePostResponse.postPreview(): UiText = when {
    !available -> UiText.Resource(R.string.messages_share_post_unavailable_message)
    author?.deleted == true -> UiText.Resource(R.string.messages_preview_post_by,
        listOf(UiText.Resource(R.string.common_deleted_account_label)))
    author?.pseudo != null -> UiText.Resource(R.string.messages_preview_post_by, listOf(author.pseudo))
    else -> UiText.Resource(R.string.messages_preview_post_label)
}

private val SharedKinds = setOf(MessageKind.NOVEL, MessageKind.CHAPTER, MessageKind.QUOTE)

/** The second line of a conversation row: « Demande envoyée » first while a request waits, « Vous : » before yours. */
internal fun DirectConversationResponse.previewLine(): List<UiText> {
    val waiting = if (status == ConversationStatus.OUTGOING_REQUEST && !readOnly) {
        listOf(UiText.Resource(R.string.messages_preview_request_sent))
    } else emptyList()

    val message = lastMessage ?: return waiting
    val preview = message.preview()
    val line = if (message.senderId != member.id) ownMessageLine(preview) else preview

    return waiting + listOf(line)
}

/** A complete preview sentence for the viewer’s own message. */
private fun ownMessageLine(body: UiText): UiText = UiText.Resource(
    R.string.messages_preview_own_message_line, listOf(UiText.Resource(R.string.messages_bubble_you_label), body))

/** « Vous : » alone, which a row puts before the book of a novel the viewer shared; null when the other one sent it. */
internal fun DirectConversationResponse.ownPrefix(): UiText? =
    if (lastMessage?.senderId?.let { it != member.id } != true) null
    else UiText.Resource(R.string.messages_preview_own_prefix)

/** The title of the novel the last message shares, which a row shows after a book; null for any other message. */
internal fun DirectConversationResponse.sharedTitle(): String? {
    val message = lastMessage?.takeUnless { it.removed || status == ConversationStatus.OUTGOING_REQUEST } ?: return null

    return message.share?.takeUnless { it.spoilerHidden }?.novelTitle?.takeIf { message.kind in SharedKinds }
}
