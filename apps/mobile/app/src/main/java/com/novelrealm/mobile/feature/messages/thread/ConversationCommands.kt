package com.novelrealm.mobile.feature.messages.thread

import com.novelrealm.client.model.ReactionResponse
import com.novelrealm.client.model.ReportReason
import com.novelrealm.mobile.core.data.messages.MessageDirectoryRepository
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.noticequeue.DeferredCommits
import com.novelrealm.mobile.feature.messages.chrome.wording
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.R
import com.novelrealm.mobile.feature.messages.conversation.ConversationExit
import com.novelrealm.mobile.feature.messages.conversation.ConversationNotice
import com.novelrealm.mobile.feature.messages.conversation.MessageRemoval
import com.novelrealm.mobile.feature.messages.conversation.withdrawn
import com.novelrealm.mobile.feature.messages.draft.ConversationOutbox
import com.novelrealm.mobile.feature.messages.draft.forgetEdit
import com.novelrealm.mobile.feature.messages.info.ReportStep
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * What a long press, a sheet or a snackbar does to the messages and to the member. A removal waits for its snackbar in
 * [scope], and is sent when the scope ends if the snackbar has not.
 */
internal class ConversationCommands(private val updates: ConversationUpdates,
    private val messages: MessageRepository, private val directory: MessageDirectoryRepository,
    private val outbox: ConversationOutbox, scope: CoroutineScope) {
    private val removals = DeferredCommits<MessageRemoval>(scope) { pending ->
        updates.submit { it.copy(removals = pending) }
    }

    /** By message, my reactions the server has not all answered. */
    private val reactions = mutableMapOf<Long, SentReactions>()

    suspend fun run(action: ConversationAction) {
        val chat = updates.snapshot().chat ?: return

        when (action) {
            ConversationAction.Block -> block(chat.member.id)
            is ConversationAction.Remove -> defer(chat.id, MessageRemoval.Sent(action.id, action.everyone))
            is ConversationAction.Discard -> discard(action.clientId)
            is ConversationAction.React -> react(action)
            is ConversationAction.OpenReport -> updates.submit { it.copy(reportStep = ReportStep(action.messageId)) }
            ConversationAction.DismissReport -> updates.submit { it.copy(reportStep = null) }
            is ConversationAction.Report -> report(chat.id, action.reason)
            is ConversationAction.ResolveNotice ->
                removals.resolve(action.id, action.result == NrNoticeResult.Performed)
            else -> Unit
        }
    }

    private suspend fun block(memberId: Long) {
        updates.submit { it.copy(blocking = true) }

        val result = directory.block(memberId)
        complete(result) { updates.submit { state -> state.copy(exit = ConversationExit.Blocked) } }

        updates.submit {
            it.copy(blocking = false, refusedBlocks = it.refusedBlocks + if (result is ApiResult.Error) 1 else 0)
        }
    }

    /**
     * One reaction per member: the same emoji again takes it back, another replaces it. The last one placed shows until
     * the server has answered them all, then the last one it accepted. The member can leave before that.
     */
    private suspend fun react(action: ConversationAction.React) = withContext(NonCancellable) {
        val chat = updates.snapshot().chat ?: return@withContext
        val account = outbox.account ?: return@withContext
        val messageId = action.message.id
        val mine = action.message.reactions.firstOrNull { it.userId != chat.member.id }?.emoji
        val emoji = action.emoji.takeUnless { it == mine }
        val sent = reactions.getOrPut(messageId) { SentReactions(mine) }

        replaceReaction(messageId, mine, emoji)

        val result = sent.place(emoji) {
            if (account == outbox.account) messages.react(chat.id, messageId, emoji) else null
        }

        if (sent.answered) {
            reactions.remove(messageId)
            replaceReaction(messageId, emoji, sent.accepted)
        }

        if (result == null) return@withContext

        complete(result) {}
        updates.reacted(chat.id, messageId)
    }

    /** Puts my reaction [to] on a message that still shows [from]: a page read since then keeps the one it brought. */
    private fun replaceReaction(messageId: Long, from: String?, to: String?) = updates.submit { state ->
        val me = state.author?.id ?: 0

        state.copy(messages = state.messages.map { message ->
            val (theirs, mine) = message.reactions.partition { it.userId == state.chat?.member?.id }

            if (message.id != messageId || mine.firstOrNull()?.emoji != from) message
            else message.copy(reactions = theirs + listOfNotNull(to?.let { ReactionResponse(it, me) }))
        })
    }

    private fun defer(chatId: Long, removal: MessageRemoval.Sent) {
        updates.submit { it.copy(revealedTime = null) }

        val message = if (removal.everyone) R.string.messages_bubble_removed_message
            else R.string.messages_bubble_deleted_message
        removals.stage(removal, UiText.Resource(message)) { commit(chatId, removal) }
    }

    /** The message leaves the outbox at once, so that it does not go while « Annuler » shows. */
    private fun discard(clientId: UUID) {
        val putBack = outbox.takeOut(clientId) ?: return

        removals.stage(MessageRemoval.Unsent(clientId), UiText.Resource(R.string.messages_bubble_deleted_message),
            restore = putBack) {}
    }

    /** The snackbar hides the message until the server answers, so that one it refused to remove comes back. */
    private suspend fun commit(chatId: Long, removal: MessageRemoval.Sent) =
        complete(messages.remove(chatId, removal.messageId, removal.everyone)) {
            outbox.change { unsent -> unsent.forgetEdit(removal.messageId) }
            applyRemoval(removal)
        }

    private fun applyRemoval(removal: MessageRemoval.Sent) = updates.submit { state ->
        val rows = if (removal.everyone) state.messages.map { if (it.id == removal.messageId) it.withdrawn() else it }
        else state.messages.filterNot { it.id == removal.messageId }

        state.copy(messages = rows, revealed = state.revealed - removal.messageId)
    }

    private suspend fun report(chatId: Long, reason: ReportReason) {
        val step = updates.snapshot().reportStep ?: return

        if (step.sending != null) return

        updates.submit { it.copy(reportStep = step.copy(sending = reason, failure = null)) }

        val result = messages.report(chatId, step.messageId, reason)
        updates.submit { it.copy(reportStep = it.reportStep?.answered(result)) }
    }

    private inline fun <T> complete(result: ApiResult<T>, success: (T) -> Unit) {
        when (result) {
            is ApiResult.Success -> success(result.data)
            is ApiResult.Error -> updates.notify(ConversationNotice(result.wording()))
        }
    }
}

/** My reactions on a message that had [accepted]. The server gets them in the order they were placed. */
private class SentReactions(accepted: String?) {
    private val turns = Mutex()
    private var latest = 0

    var answered = false
        private set
    var accepted = accepted
        private set

    /** Only the latest tap still waiting gets a turn, even when the member picked the same emoji twice. */
    suspend fun place(emoji: String?, send: suspend () -> ApiResult<Unit>?): ApiResult<Unit>? {
        val turn = ++latest

        return turns.withLock {
            if (turn != latest) return@withLock null

            val result = send()
            answered = turn == latest

            if (result is ApiResult.Success) accepted = emoji

            result
        }
    }
}
