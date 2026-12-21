package com.novelrealm.mobile.feature.messages.draft

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.EditRequest
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.ReplyResponse
import com.novelrealm.mobile.core.network.hasReason
import com.novelrealm.mobile.core.data.messagecache.readOnly
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.WriteFate
import com.novelrealm.mobile.core.network.writeFate
import com.novelrealm.mobile.core.ui.mention.applyMention
import com.novelrealm.mobile.feature.messages.chrome.wording
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.ConversationNotice
import com.novelrealm.mobile.feature.messages.thread.ConversationUpdates
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

/**
 * The draft and the messages on their way, kept across process death. A send that fails for now, by [writeFate],
 * waits: it goes again when the network comes back, and on its own in [scope], later and later while the server keeps
 * failing.
 */
internal class ConversationOutbox(private val updates: ConversationUpdates,
    private val repository: MessageRepository, private val saved: SavedStateHandle, scope: CoroutineScope) {
    private val posting = Mutex()
    private val resend = Resend(scope) { online() }

    init {
        val restored = saved.get<String>("outbox")?.let { Json.decodeFromString<List<PendingMessage>>(it) }.orEmpty()
        val draft = saved.get<String>("draft")?.let { Json.decodeFromString<MessageDraft>(it) } ?: MessageDraft()
        updates.submit { it.copy(draft = draft, pending = restored.map { row -> row.copy(waiting = !row.failed) }) }
    }

    fun compose(action: ConversationAction) {
        val state = updates.snapshot()
        val draft = state.draft
        val next = when (action) {
            is ConversationAction.Text -> draft.copy(text = action.value)
            is ConversationAction.Reply -> draft.copy(reply = action.message.replyPreview(), editingId = null)
            is ConversationAction.Edit -> {
                updates.submit { it.copy(stash = it.stash ?: draft) }
                MessageDraft(text = action.message.text.orEmpty(), editingId = action.message.id,
                    mentions = action.message.mentions)
            }
            is ConversationAction.Gif -> draft.copy(kind = MessageKind.GIF,
                gif = action.gif, share = null)
            is ConversationAction.Share -> draft.copy(kind = action.kind, share = action.card, gif = null)
            is ConversationAction.Mention -> draft.copy(text = applyMention(draft.text, action.member.pseudo),
                mentions = (draft.mentions + action.member).distinctBy { it.id }.take(MENTION_LIMIT))
            ConversationAction.CancelContext -> draft.cancelled(state.stash)
            else -> return
        }

        if (action is ConversationAction.CancelContext && draft.editingId != null) {
            updates.submit { it.copy(stash = null) }
        }

        setDraft(next)

        if (action is ConversationAction.Reply) updates.submit { it.copy(focusField = true) }
    }

    fun clearAttachment() = setDraft(updates.snapshot().draft.let { MessageDraft(text = it.text,
        mentions = it.mentions, reply = it.reply) })

    suspend fun send() {
        val current = updates.snapshot()
        val id = current.chat?.id ?: return
        val draft = current.draft

        when {
            !current.canWrite || !draft.valid || current.busy -> Unit
            current.firstRequest && draft.split().size > 1 ->
                updates.notify(ConversationNotice(UiText.Resource(R.string.messages_outbox_request_one_message)))
            draft.editingId != null -> edit(id, draft, draft.editingId)
            else -> sendNew(id, draft)
        }
    }

    private suspend fun sendNew(id: Long, draft: MessageDraft) {
        val now = Instant.now()
        val entries = draft.split().mapIndexed { index, part ->
            PendingMessage.from(part, now.plusMillis(index.toLong()))
        }

        setDraft(MessageDraft())
        updates.submit { it.copy(pending = it.pending + entries) }
        persist()

        for ((index, entry) in entries.withIndex()) {
            if (!post(id, entry)) {
                val remaining = entries.drop(index)
                val restore = if (index == 0) draft else entry.draft
                updates.restoreAfterDecline(remaining) { setDraft(restore) }
                persist()

                break
            }
        }
    }

    suspend fun retry(key: UUID) {
        val entry = updates.snapshot().pending.find { it.clientId == key && (it.failed || it.waiting) } ?: return
        val id = updates.snapshot().chat?.id ?: return

        post(id, entry)
    }

    /** The network is back: every waiting message goes again, oldest first, with its own client id. */
    suspend fun online() {
        val id = updates.snapshot().chat?.id ?: return

        val waiting = updates.snapshot().pending.filter { it.waiting }.sortedBy { it.time }

        for (entry in waiting) {
            val pending = updates.snapshot().pending.any { it.key == entry.key && it.waiting }

            if (pending && !post(id, entry)) {
                updates.pauseWaiting()
                persist()

                break
            }
        }
    }

    /** Sends [entry] unless it left the outbox while this send waited for the one before, so that it goes once. */
    private suspend fun post(id: Long, entry: PendingMessage): Boolean = posting.withLock {
        val current = updates.snapshot()

        if (current.readOnly || current.pending.none { it.key == entry.key }) return@withLock true

        updates.mark(entry.key) { it.sending() }

        when (val result = repository.send(id, entry.draft.request(entry.clientId))) {
            is ApiResult.Success -> {
                resend.reset()
                updates.submit { state ->
                    state.copy(pending = state.pending.filterNot { it.key == entry.key },
                        messages = (state.messages + result.data).distinctBy { it.id }.sortedBy { it.id })
                }
            }
            is ApiResult.Error -> {
                if (result.reason == "COMMUNITY_TERMS_REQUIRED") {
                    updates.mark(entry.key) { it.afterError(result) }
                    persist()

                    return@withLock false
                }

                updates.failed(entry, result, resend::later)
            }
        }

        persist()
        true
    }

    private suspend fun edit(id: Long, draft: MessageDraft, messageId: Long) {
        updates.submit { it.copy(busy = true) }

        when (val result = repository.edit(id, messageId, EditRequest(draft.text.trim(), draft.mentionedIds))) {
            is ApiResult.Success -> {
                updates.submit { current ->
                    current.copy(messages = current.messages.map { if (it.id == messageId) result.data else it })
                }

                if (updates.snapshot().draft == draft) setDraft(updates.snapshot().stash ?: MessageDraft())
                updates.submit { it.copy(stash = null) }
            }
            is ApiResult.Error -> updates.notify(ConversationNotice(result.wording()))
        }

        updates.submit { it.copy(busy = false) }
    }

    fun reconcile() {
        val keys = updates.snapshot().messages.mapNotNull { it.clientId?.toString() }.toSet()
        updates.submit { state ->
            val pending = state.pending.filterNot { it.key in keys }
            val peer = state.chat?.takeIf { it.readOnly }?.member ?: return@submit state.copy(pending = pending)
            state.copy(draft = state.draft.withoutProfile(peer), stash = state.stash?.withoutProfile(peer),
                pending = pending.map {
                    it.copy(draft = it.draft.withoutProfile(peer), failed = true, waiting = false)
                })
        }

        if (updates.snapshot().readOnly) saved["draft"] = Json.encodeToString(updates.snapshot().draft)
        persist()
    }

    private fun setDraft(draft: MessageDraft) {
        val accepted = draft.withTextLimit()
        saved["draft"] = Json.encodeToString(accepted)
        updates.submit { it.copy(draft = accepted) }

        if (accepted != draft) {
            updates.notify(ConversationNotice(UiText.Resource(R.string.messages_outbox_character_limit)))
        }
    }

    private fun persist() { saved["outbox"] = Json.encodeToString(updates.snapshot().pending) }
}

/** Keep a newer draft intact. Otherwise return the unposted attachment and text to the editor together. */
private fun ConversationUpdates.restoreAfterDecline(entries: List<PendingMessage>, restore: () -> Unit) {
    val keys = entries.map { it.key }.toSet()

    if (snapshot().draft == MessageDraft()) {
        submit { state -> state.copy(pending = state.pending.filterNot { it.key in keys }) }
        restore()
    } else {
        entries.forEach { entry -> mark(entry.key) { it.copy(failed = true, waiting = false) } }
    }
}

/** After declining the rules, resume only by an explicit retry, even after the next connectivity change. */
private fun ConversationUpdates.pauseWaiting() = submit { state ->
    state.copy(pending = state.pending.map { if (it.waiting) it.copy(failed = true, waiting = false) else it })
}

private const val FIRST_RESEND_MILLIS = 5_000L
private const val LAST_RESEND_MILLIS = 300_000L

/**
 * Sends the waiting messages again, through [send], after a pause that doubles up to a few minutes while the sends keep
 * failing, and starts over once one goes.
 */
private class Resend(private val scope: CoroutineScope, private val send: suspend () -> Unit) {
    private var job: Job? = null
    private var pause = FIRST_RESEND_MILLIS

    fun later() {
        if (job != null) return

        val wait = pause

        pause = (pause * 2).coerceAtMost(LAST_RESEND_MILLIS)
        job = scope.launch {
            delay(wait)
            job = null
            send()
        }
    }

    fun reset() {
        pause = FIRST_RESEND_MILLIS
    }
}

/**
 * Settles a send that failed: a failure for now waits and [later] sends it again; a refusal fails it, with a notice,
 * or closes the field when the member may not write here. An answer that did not decode came with the message on the
 * server, which the next refresh shows.
 */
private fun ConversationUpdates.failed(entry: PendingMessage, error: ApiResult.Error, later: () -> Unit) {
    when (error.writeFate) {
        WriteFate.Delivered -> submit { current ->
            current.copy(pending = current.pending.filterNot { it.key == entry.key })
        }
        WriteFate.Later -> {
            mark(entry.key) { it.afterError(error) }
            later()
        }
        WriteFate.Refused -> {
            mark(entry.key) { it.afterError(error) }

            if (error.hasReason("RECIPIENT_REFUSES_MESSAGES", HTTP_FORBIDDEN)) submit { it.copy(refused = true) }
            else notify(ConversationNotice(error.wording()))
        }
    }
}

private fun DirectMessageResponse.replyPreview() = ReplyResponse(text, id, kind, removed, senderId)

private fun ConversationUpdates.mark(key: String, change: (PendingMessage) -> PendingMessage) = submit { current ->
    current.copy(pending = current.pending.map { if (it.key == key) change(it) else it })
}
