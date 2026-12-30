package com.novelrealm.mobile.feature.messages.mailbox

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.CursorPageResponseDirectConversationResponse
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.EventKind
import com.novelrealm.client.model.MessagingStreamResponse
import com.novelrealm.client.model.ReportReason
import com.novelrealm.mobile.core.data.messagecache.CachedInbox
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxRepository
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.messages.MessageDirectoryRepository
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.core.data.messages.MessagingLiveRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.ui.paging.NextPage
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.messages.chrome.wording
import com.novelrealm.mobile.feature.messages.info.ReportStep
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeParseException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val SEARCH_DELAY = 220L
private val TYPING_FALLBACK: Duration = Duration.ofSeconds(6)
private const val FILTER = "filter"

/**
 * The list of one filter of the mailbox, which its [saved] state names; each filter has its own, so that each keeps its
 * rows and its search.
 */
internal class MailboxViewModel(
    private val repository: ConversationRepository,
    private val liveRepository: MessagingLiveRepository,
    private val outbox: MessageOutboxRepository,
    directoryRepository: MessageDirectoryRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val filter = saved.get<String>(FILTER)?.let { MailboxFilter.valueOf(it) } ?: MailboxFilter.All
    private val folder = filter.folder
    private val state = MutableStateFlow(MailboxUiState(folder, saved["query"] ?: ""))
    val uiState: StateFlow<MailboxUiState> = state
    private var stream: Job? = null
    private var loading: Job? = null
    private var depth = 1
    private val writes = Mutex()
    private val cache = repository.currentCache
    private val account = outbox.account
    private val requests = MailboxRequests(MailboxRequestRepositories(repository, outbox.messages,
        directoryRepository), viewModelScope, { state.value }) { change -> state.update(change) }
    private val cacheable get() = filter == MailboxFilter.All && state.value.query.isEmpty()

    init {
        viewModelScope.launch {
            repository.leftConversations.collect { chatId -> state.update { it.without(chatId) } }
        }
    }

    fun onAction(action: MailboxAction) {
        when (action) {
            MailboxAction.Start -> start()
            MailboxAction.Stop -> stream?.cancel()
            MailboxAction.Retry -> load()
            MailboxAction.More, MailboxAction.RetryMore -> with(state.value) {
                if (pagingEnabled && nextPage.canStart(action == MailboxAction.RetryMore)) load(more = true)
            }
            is MailboxAction.Search -> search(action.value)
            is MailboxAction.Change -> change(action)
            is MailboxAction.MarkRead -> markRead(action.chat)
            is MailboxAction.NoticeTaken -> state.update {
                it.copy(notices = it.notices.filterNot { notice -> notice.id == action.id })
            }
            else -> requests.run(action)
        }
    }

    private fun start() {
        showCached()
        load()
        stream?.cancel()
        stream = viewModelScope.launch {
            launch { liveRepository.bursts().collect { load() } }
            liveRepository.events.collect(::receive)
        }
    }

    private fun showCached() {
        if (state.value.lacksRows && cacheable) viewModelScope.launch {
            cache?.inbox()?.let { cached ->
                cached.rows.forEach { outbox.firstMessages.attach(it, account) }
                state.update { it.standingIn(cached) }
            }
        }
    }

    private fun receive(event: MessagingStreamResponse) {
        val chatId = event.conversationId

        if (event.kind != EventKind.TYPING) {
            if (chatId != null) state.update { it.withTyping(chatId, null) }
        } else if (chatId != null) {
            val until = if (event.typing == true) typingEnd(event.expiresAt) else null
            state.update { it.withTyping(chatId, until) }
            until?.let { expire(chatId, it) }
        }
    }

    private fun expire(chatId: Long, until: Instant) = viewModelScope.launch {
        delay(Duration.between(Instant.now(), until).toMillis().coerceAtLeast(0))
        state.update { if (it.typingUntil[chatId] == until) it.withTyping(chatId, null) else it }
    }

    private fun search(query: String?) {
        saved["query"] = query.orEmpty()
        state.update { it.copy(query = query.orEmpty(), searching = query != null, nextPage = NextPage()) }
        depth = 1
        load(wait = true)
        showCached()
    }

    private fun load(more: Boolean = false, wait: Boolean = false) {
        loading?.cancel()

        val current = state.value
        state.update { it.started(more) }
        loading = viewModelScope.launch {
            if (wait) delay(SEARCH_DELAY)

            val result = if (more) repository.list(folder, current.query, current.nextPage.cursor)
            else repository.firstPages(folder, current.query, depth)
            ensureActive()

            when (result) {
                is ApiResult.Error -> {
                    state.update { it.failed(more, result.wording()) }
                    showCached()
                }
                is ApiResult.Success -> loaded(result.data, more)
            }
        }
    }

    /** Append to the current rows, including read and request changes made while this page was on its way. */
    private suspend fun loaded(page: CursorPageResponseDirectConversationResponse, more: Boolean) {
        if (more) depth++

        page.items.forEach { outbox.firstMessages.attach(it, account) }
        state.update { it.loaded(more, page.items, page.nextCursor) }

        val unread = if (more) null else liveRepository.unread().dataOrNull()

        if (unread != null && cacheable) cache?.saveInbox(CachedInbox(page.items, page.nextCursor, unread))
    }

    private fun change(action: MailboxAction.Change) = viewModelScope.launch {
        writes.withLock {
            val mailbox = state.value
            val chat = mailbox.rows.find { it.id == action.chat.id } ?: return@withLock
            val previous = action.command.isActive(chat)

            when (val result = repository.update(chat.id, action.command.patch(!previous))) {
                is ApiResult.Success -> {
                    state.update {
                        if (it.query == mailbox.query) it.changed(result.data, action.command) else it
                    }

                    load()
                }
                is ApiResult.Error -> state.update { it.refused(result.wording()) }
            }
        }
    }

    private fun markRead(chat: DirectConversationResponse) {
        val last = chat.lastMessage ?: return

        state.update { it.markedRead(chat.id) }

        viewModelScope.launch {
            if (repository.read(chat.id, last.id) is ApiResult.Error) load()
        }
    }

    companion object {
        fun factory(filter: MailboxFilter) = viewModelFactory { initializer {
            val container = appContainer()
            val saved = createSavedStateHandle().apply { set(FILTER, filter.name) }

            MailboxViewModel(container.conversationRepository, container.messagingLiveRepository,
                container.messageOutbox, container.messageDirectoryRepository, saved)
        } }
    }
}

private data class MailboxRequestRepositories(val conversations: ConversationRepository,
    val messages: MessageRepository, val directory: MessageDirectoryRepository)

/** What a request of the list answers: its acceptance, and the report and block steps opened on it. */
private class MailboxRequests(private val repositories: MailboxRequestRepositories, private val scope: CoroutineScope,
    private val snapshot: () -> MailboxUiState, private val update: ((MailboxUiState) -> MailboxUiState) -> Unit) {
    private var current: RequestSafety? = null

    fun run(action: MailboxAction) {
        when (action) {
            is MailboxAction.Accept -> accept(action.chat)
            is MailboxAction.OpenSafety -> set(RequestSafety(action.chat, ReportStep().takeUnless { action.block }))
            MailboxAction.CloseSafety -> set(null)
            is MailboxAction.Report -> current?.let { report(it, action.reason) }
            MailboxAction.Block -> current?.let(::block)
            else -> Unit
        }
    }

    private fun accept(chat: DirectConversationResponse) {
        if (chat.id in snapshot().answering) return

        update { it.copy(answering = it.answering + chat.id) }
        scope.launch {
            val result = repositories.conversations.decide(chat.id, true)

            update {
                if (result is ApiResult.Error) it.copy(answering = it.answering - chat.id).refused(result.wording())
                else it.accepted(chat.id)
            }
        }
    }

    private fun set(safety: RequestSafety?) {
        current = safety
        update { it.copy(safety = safety) }
    }

    private fun report(safety: RequestSafety, reason: ReportReason) {
        val step = safety.report ?: return

        if (step.sending != null) return
        set(safety.copy(report = step.copy(sending = reason, failure = null)))
        scope.launch {
            val result = repositories.messages.report(safety.chat.id, null, reason)
            current?.takeIf { it.chat.id == safety.chat.id }?.let { set(it.copy(report = step.answered(result))) }
        }
    }

    private fun block(safety: RequestSafety) {
        if (safety.blocking) return

        set(safety.copy(blocking = true))
        scope.launch {
            val chat = safety.chat
            val result = repositories.directory.block(chat.member.id)
            current = null

            // The step closes on a refusal too: its sheet would cover the notice that says why.
            update {
                if (result is ApiResult.Error) it.copy(safety = null).refused(result.wording()) else it.blocked(chat.id)
            }
        }
    }
}

private fun typingEnd(expiresAt: String?): Instant = try {
    expiresAt?.let(Instant::parse)
} catch (_: DateTimeParseException) {
    null
} ?: Instant.now().plus(TYPING_FALLBACK)
