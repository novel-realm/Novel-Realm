package com.novelrealm.mobile.feature.messages.thread

import com.novelrealm.client.model.EventKind
import com.novelrealm.client.model.MessagingStreamResponse
import com.novelrealm.mobile.feature.messages.conversation.ConversationNotice
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Apply updates to the latest state because other operations can finish after the initial snapshot. */
internal class ConversationUpdates(
    val snapshot: () -> ConversationUiState,
    val submit: ((ConversationUiState) -> ConversationUiState) -> Unit,
) {
    private val reactions = MutableSharedFlow<MessagingStreamResponse>()
    val reactionChanges = reactions.asSharedFlow()

    suspend fun reacted(chat: Long, message: Long) = reactions.emit(messageUpdate(chat, message))

    /** Queues [notice] after the snackbars already waiting. */
    fun notify(notice: ConversationNotice) = submit { it.copy(notices = it.notices + notice) }
}

internal fun changeTo(chat: Long, message: Long): Set<MessagingStreamResponse> = setOf(messageUpdate(chat, message))

private fun messageUpdate(chat: Long, message: Long) =
    MessagingStreamResponse(chat, null, EventKind.UPDATED, message, null)
