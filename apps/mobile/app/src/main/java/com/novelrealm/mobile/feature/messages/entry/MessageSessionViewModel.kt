package com.novelrealm.mobile.feature.messages.entry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.EventKind
import com.novelrealm.client.model.UnreadResponse
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxRepository
import com.novelrealm.mobile.core.data.messageoutbox.UnsentMessages
import com.novelrealm.mobile.core.data.messageoutbox.of
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.messages.Mailbox
import com.novelrealm.mobile.core.data.messages.MessagingLiveRepository
import com.novelrealm.mobile.core.data.messages.MessagingUpdate
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.ui.noticequeue.DeferredCommits
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import com.novelrealm.mobile.core.ui.noticequeue.keys
import com.novelrealm.mobile.core.ui.noticequeue.notices
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.messages.chrome.wording
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A conversation leaving the lists: deleted for the viewer, or a request refused. */
internal data class ConversationRemoval(val conversationId: Long, val refuse: Boolean)

internal data class MessageSessionUiState(
    val unread: UnreadResponse = NO_UNREAD,
    val removals: List<PendingCommit<ConversationRemoval>> = emptyList(),
    val notes: List<NrNotice> = emptyList(),
    /** The conversations that keep a message the server refused. */
    val refused: Set<Long> = emptySet(),
) {
    val removed: Set<Long> get() = removals.keys().mapTo(mutableSetOf()) { it.conversationId }

    /** The snackbars of the session: the removals with their « Annuler », then the plain notes. */
    val notices: List<NrNotice> get() = removals.notices() + notes
}

internal val NO_UNREAD = UnreadResponse(archivedCount = 0, requestCount = 0, requestUnreadCount = 0,
    unreadConversationCount = 0, unreadCount = 0)

/** The lists that hold every message still to be delivered: the inbox is read through its unread conversations. */
private val AWAITING_DELIVERY = listOf(Mailbox.Unread, Mailbox.Requests, Mailbox.Archived)

internal sealed interface MessageSessionAction {
    data object Start : MessageSessionAction
    data object Stop : MessageSessionAction

    data class Network(val available: Boolean) : MessageSessionAction
    data class Remove(val removal: ConversationRemoval) : MessageSessionAction
    data class Resolve(val id: String, val result: NrNoticeResult) : MessageSessionAction

    /** Shows [notice] on the screen the member is on, which may no longer be the one it comes from. */
    data class Say(val notice: NrNotice) : MessageSessionAction
}

/**
 * Lives as long as the activity: the unread counts, deliveries, and what its snackbar says over any screen, such as the
 * removal of a conversation, whose unsent messages stay held back until it is settled.
 */
internal class MessageSessionViewModel(
    private val liveRepository: MessagingLiveRepository,
    private val conversationRepository: ConversationRepository,
    private val outbox: MessageOutboxRepository,
    private val relationships: RelationshipRepository,
) : ViewModel() {
    private val state = MutableStateFlow(MessageSessionUiState())
    val uiState: StateFlow<MessageSessionUiState> = state
    private val removals = DeferredCommits<ConversationRemoval>(viewModelScope) { pending ->
        state.update { it.copy(removals = pending) }
    }

    private var job: Job? = null

    init {
        viewModelScope.launch {
            outbox.unsent.collect { unsent ->
                state.update { it.copy(refused = unsent.filterValues(UnsentMessages::refused).keys) }
            }
        }
    }

    fun onAction(action: MessageSessionAction) {
        when (action) {
            MessageSessionAction.Start -> if (job?.isActive != true) job = viewModelScope.launch {
                // A local block changes the count even if the messaging stream is disconnected.
                launch { relationships.restrictionChanges.collect { refreshUnread(changed = true) } }
                refreshUnread()
                liveRepository.sessionBursts.collect(::receive)
            }
            MessageSessionAction.Stop -> job?.cancel()
            is MessageSessionAction.Network -> {
                liveRepository.networkChanged(action.available)

                if (action.available) outbox.online()
            }
            is MessageSessionAction.Remove -> remove(action.removal)
            is MessageSessionAction.Resolve -> {
                removals.resolve(action.id, action.result == NrNoticeResult.Performed)
                state.update { it.copy(notes = it.notes.filterNot { note -> note.id == action.id }) }
            }
            is MessageSessionAction.Say -> say(action.notice)
        }
    }

    private fun remove(removal: ConversationRemoval) {
        val id = removal.conversationId

        if (id in state.value.removed) return

        val message = if (removal.refuse) R.string.messages_entry_request_declined_message
            else R.string.messages_entry_conversation_deleted_message
        val before = outbox.unsent.value.of(id)

        outbox.change(id) { it.copy(removing = true) }
        removals.stage(removal, UiText.Resource(message), restore = { goOn(id) }) { commit(removal, before) }
    }

    /** The conversation stays, and its messages leave again. */
    private fun goOn(id: Long) = outbox.send(id) { it.copy(removing = false) }

    /**
     * Sends a removal whose snackbar ended: the conversation goes with what it had not sent [before]. When the server
     * refuses it or is out of reach, the snackbar says so and the conversation comes back as it was.
     */
    private suspend fun commit(removal: ConversationRemoval, before: UnsentMessages) {
        val result = if (removal.refuse) conversationRepository.decide(removal.conversationId, false)
            else conversationRepository.delete(removal.conversationId)

        when (result) {
            is ApiResult.Success -> outbox.send(removal.conversationId) { it.writtenSince(before) }
            is ApiResult.Error -> {
                goOn(removal.conversationId)
                say(NrNotice(UUID.randomUUID().toString(), result.wording()))
            }
        }

        refreshUnread(changed = true)
    }

    private fun say(notice: NrNotice) = state.update { it.copy(notes = it.notes + notice) }

    private suspend fun refreshUnread(changed: Boolean = false) {
        liveRepository.unread(changed).dataOrNull()?.let { unread -> state.update { it.copy(unread = unread) } }
    }

    /** The last message of a conversation acknowledges those before it: a burst asks for one receipt each. */
    private suspend fun receive(burst: Set<MessagingUpdate>) {
        refreshUnread()

        val messages = burst.filter { it.event.kind == EventKind.MESSAGE }

        for (id in messages.mapNotNull { it.event.conversationId }.distinct()) {
            val chat = conversationRepository.get(id).dataOrNull() ?: continue

            chat.lastMessage?.takeIf { it.senderId == chat.member.id }?.let {
                conversationRepository.delivered(chat.id, it.id)
            }
        }

        if (burst.any { it.opened } && state.value.unread.unreadCount > 0) catchUpDelivery()
    }

    private suspend fun catchUpDelivery() {
        AWAITING_DELIVERY.forEach { catchUpFolder(it) }
    }

    private suspend fun catchUpFolder(folder: Mailbox) {
        var cursor: String? = null

        do {
            val page = conversationRepository.list(folder, cursor = cursor).dataOrNull() ?: break

            for (chat in page.items) {
                chat.lastMessage?.takeIf { chat.unreadCount > 0 && it.senderId == chat.member.id }?.let {
                    conversationRepository.delivered(chat.id, it.id)
                }
            }

            cursor = page.nextCursor
        } while (cursor != null)
    }

    companion object {
        val Factory = viewModelFactory { initializer {
            val container = appContainer()
            MessageSessionViewModel(container.messagingLiveRepository, container.conversationRepository,
                container.messageOutbox, container.relationshipRepository)
        } }
    }
}
