package com.novelrealm.mobile.feature.messages.conversation

import androidx.annotation.StringRes
import com.novelrealm.client.model.CommonNovelsResponse
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.MemberProfileResponse
import com.novelrealm.client.model.MessagingCandidateResponse
import com.novelrealm.client.model.MessagingReach
import com.novelrealm.client.model.QuoteAnchorResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messagecache.readOnly
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.veil.NrVeilUiState
import com.novelrealm.mobile.core.ui.gif.GifFavoriteSet
import com.novelrealm.mobile.core.ui.gifpicker.picker.GifPickerUiState
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import com.novelrealm.mobile.core.ui.noticequeue.keys
import com.novelrealm.mobile.core.ui.postcaption.postVeil
import com.novelrealm.mobile.feature.messages.info.ReportStep
import java.util.UUID

/** A message leaving the timeline: hidden for the viewer or withdrawn for both, or dropped before it was sent. */
internal sealed interface MessageRemoval {
    data class Sent(val messageId: Long, val everyone: Boolean) : MessageRemoval
    data class Unsent(val clientId: UUID) : MessageRemoval
}

/** Pending removals carry their own undo control, separate from ordinary notices. */
internal data class ConversationNotice(val message: UiText, val id: String = UUID.randomUUID().toString()) {
    val notice get() = NrNotice(id, message)
}

/** Only deletion and refusal leave a pending operation for the mailbox to undo. */
internal enum class ConversationExit { Delete, Refuse, Blocked }

internal data class ConversationUiState(
    val chat: DirectConversationResponse? = null,
    val messages: List<DirectMessageResponse> = emptyList(),
    val pending: List<PendingMessage> = emptyList(),
    val before: Long? = null,
    val loading: Boolean = true,
    val loadingOlder: Boolean = false,
    val olderFailed: Boolean = false,
    val error: UiText? = null,
    val draft: MessageDraft = MessageDraft(),
    val author: DirectMemberResponse? = null,
    val profile: MemberProfileResponse? = null,
    val reach: MessagingReach? = null,
    val common: CommonNovelsResponse? = null,
    val typing: Boolean = false,
    val picker: GifPickerUiState = GifPickerUiState(),
    val gifAvailable: Boolean = false,
    /** The reader's favourite GIFs, for the heart on each GIF of the conversation. */
    val gifFavorites: GifFavoriteSet = GifFavoriteSet(),
    val busy: Boolean = false,
    val exit: ConversationExit? = null,
    val anchor: QuoteAnchorResponse? = null,
    val revealed: Set<Long> = emptySet(),
    val revealedTime: Long? = null,
    val focusField: Boolean = false,
    val jumpTo: Long? = null,
    val notices: List<ConversationNotice> = emptyList(),
    val removals: List<PendingCommit<MessageRemoval>> = emptyList(),
    val reportStep: ReportStep? = null,
    val blocking: Boolean = false,
    val refusedBlocks: Int = 0,
) {
    val readOnly get() = chat?.readOnly == true

    /** What stands in place of the field of a read-only conversation, which never says that the viewer was blocked. */
    @get:StringRes
    val readOnlyNotice: Int? get() = when {
        chat?.member?.deleted == true -> R.string.messages_conversation_read_only
        readOnly -> R.string.messages_conversation_closed
        else -> null
    }

    /** A member who was blocked cannot erase what the other may still report; a deleted account reports nothing. */
    val canUnsend get() = !readOnly || chat?.member?.deleted == true
    val canWrite get() = !readOnly && !closedToYou &&
        (chat?.status in setOf(ConversationStatus.DRAFT, ConversationStatus.ACTIVE) ||
            outgoing && draft.editingId != null)

    /** A member who takes no more messages still takes the reactions of a conversation they accepted. */
    val canReact get() = !readOnly && chat?.status == ConversationStatus.ACTIVE
    val incoming get() = chat?.status == ConversationStatus.INCOMING_REQUEST
    val outgoing get() = chat?.status == ConversationStatus.OUTGOING_REQUEST
    val canEditRequest get() = outgoing && !readOnly && !closedToYou
    val firstRequest get() = reach == MessagingReach.REQUEST && chat?.status == ConversationStatus.DRAFT

    /** The one message of the first request waits for the network, leaves, or has left without the screen saying so. */
    val requestTaken get() = firstRequest && (messages.isNotEmpty() || pending.any { !it.failed })
    val closedToYou get() = reach == MessagingReach.CLOSED
    val ready get() = chat != null && !loading

    /** The messages as the timeline shows them: the removals waiting for their snackbar already applied. */
    val visibleMessages: List<DirectMessageResponse> get() {
        val pendingRemovals = removals.keys().filterIsInstance<MessageRemoval.Sent>()
            .associate { it.messageId to it.everyone }

        if (pendingRemovals.isEmpty()) return messages

        return messages.mapNotNull { message ->
            when (pendingRemovals[message.id]) {
                null -> message
                true -> message.withdrawn()
                false -> null
            }
        }
    }
}

internal val DirectMessageResponse.withheld: Boolean
    get() = spoilerHidden || post?.spoilerHidden == true || share?.spoilerHidden == true

internal fun DirectMessageResponse.messageVeil(mine: Boolean, revealed: Boolean = false) =
    // A plain message has no chapter. Its mailbox preview withholds the words solely because of the mark.
    NrVeilUiState(withheld && !(spoiler && share == null && post == null),
        spoiler || share?.spoiler == true || post?.spoiler == true, mine, revealed && !withheld).reason

/** A sender can see their own note even when the original post is still veiled. */
internal fun DirectMessageResponse.cardVeil(mine: Boolean, revealed: Boolean = false) =
    messageVeil(mine, revealed) ?: post?.post?.postVeil(revealed)

internal fun DirectMessageResponse.withdrawn() = copy(removed = true, text = null, share = null, post = null,
    gifUrl = null, reply = null, reactions = emptyList(), mentions = emptyList())

/** What writing to the member meets; the field of a conversation with no message yet opens on the first answer. */
internal fun ConversationUiState.reached(member: MessagingCandidateResponse): ConversationUiState =
    if (readOnly) this else copy(reach = member.reach, common = member.commonNovels,
        focusField = focusField || reach == null && chat?.status == ConversationStatus.DRAFT)

/** The state once the screen acknowledged [action], which asks nothing of the server. */
internal fun ConversationUiState.settled(action: ConversationAction): ConversationUiState = when (action) {
    ConversationAction.AnchorOpened -> copy(anchor = null)
    ConversationAction.FieldFocused -> copy(focusField = false)
    ConversationAction.Jumped -> copy(jumpTo = null)
    ConversationAction.DeleteConversation -> copy(exit = ConversationExit.Delete)
    is ConversationAction.RevealTime -> copy(revealedTime = action.id.takeUnless { it == revealedTime })
    else -> this
}
