package com.novelrealm.mobile.feature.messages.conversation

import com.novelrealm.mobile.core.ui.gifpicker.picker.GifPickerAction
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.ReportReason
import com.novelrealm.mobile.core.data.messageoutbox.DraftBook
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import java.util.UUID

internal sealed interface ConversationAction {
    data class Picker(val action: GifPickerAction) : ConversationAction

    data object Start : ConversationAction
    data object Stop : ConversationAction
    data object Refresh : ConversationAction
    data object Older : ConversationAction
    data object Send : ConversationAction
    data object CancelContext : ConversationAction
    data object ToggleSpoiler : ConversationAction
    data object ClearAttachment : ConversationAction
    data object AnchorOpened : ConversationAction
    data object FieldFocused : ConversationAction
    data object Jumped : ConversationAction
    data object Block : ConversationAction
    data object DeleteConversation : ConversationAction
    data class Decide(val accept: Boolean) : ConversationAction
    data class Read(val id: Long) : ConversationAction
    data class Text(val value: String) : ConversationAction
    data class Gif(val gif: GifResponse) : ConversationAction
    data class ToggleGifFavorite(val gif: GifResponse) : ConversationAction
    data class Share(val kind: MessageKind, val card: MessageShareResponse, val book: DraftBook? = null) :
        ConversationAction
    /** Mentions [member], whose name [text] now holds in place of the « @ » being typed. */
    data class Mention(val member: DirectMemberResponse, val text: String) : ConversationAction
    data class Reply(val message: DirectMessageResponse) : ConversationAction
    data class Edit(val message: DirectMessageResponse) : ConversationAction
    data class Retry(val clientId: UUID) : ConversationAction
    data class Rework(val clientId: UUID) : ConversationAction
    data class Discard(val clientId: UUID) : ConversationAction
    data class React(val message: DirectMessageResponse, val emoji: String) : ConversationAction
    data class Remove(val id: Long, val everyone: Boolean) : ConversationAction
    data class OpenReport(val messageId: Long?) : ConversationAction
    data object DismissReport : ConversationAction
    data class Report(val reason: ReportReason) : ConversationAction
    data class Reveal(val id: Long) : ConversationAction
    data class Anchor(val id: Long) : ConversationAction
    data class RevealTime(val id: Long) : ConversationAction
    data class JumpToReply(val id: Long) : ConversationAction
    data class Mute(val value: Boolean) : ConversationAction
    data class Pin(val value: Boolean) : ConversationAction
    data class Archive(val value: Boolean) : ConversationAction
    data class ResolveNotice(val id: String, val result: NrNoticeResult) : ConversationAction
}
