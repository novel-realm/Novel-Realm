package com.novelrealm.mobile.feature.inbox.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.inbox.InboxRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isConnectionFailure
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.noticequeue.DeferredCommits
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class InboxViewModel(
    private val inboxRepository: InboxRepository,
    private val relationships: RelationshipRepository,
) : ViewModel() {
    private val state = MutableStateFlow(InboxUiState())
    val uiState: StateFlow<InboxUiState> = state.asStateFlow()
    private val receiptWrites = Mutex()
    private val refusals = DeferredCommits<String>(viewModelScope) { pending ->
        state.update { it.copy(refusals = pending) }
    }

    private var pageJob: Job? = null
    private var loadedPages = 1

    init {
        viewModelScope.launch { inboxRepository.changes.collect { load() } }
        viewModelScope.launch { followOpening() }
        viewModelScope.launch {
            relationships.answeredRequests.collect { member -> state.update { it.withoutRequestOf(member) } }
        }
    }

    fun onAction(action: InboxAction) {
        when (action) {
            InboxAction.Back, is InboxAction.OpenMember, is InboxAction.Open -> Unit
            InboxAction.Retry -> load(asked = true)
            InboxAction.LoadMore -> loadMore()
            is InboxAction.ShowUnreadOnly -> filter(action.unreadOnly)
            InboxAction.MarkAllRead -> if (state.value.visibleCount > 0) write(null, true)
            is InboxAction.ChangeRead -> change(action.ids, action.read)
            is InboxAction.AnswerRequest -> if (action.accept) accept(action.notice) else refuse(action.notice)
            is InboxAction.NoticeHandled -> if (!refusals.resolve(action.id, action.undo)) state.update { inbox ->
                inbox.copy(notices = inbox.notices.filterNot { it.id == action.id })
            }
        }
    }

    /** A row its tap read stays so until the list read after it arrives, rather than turning unread in between. */
    private suspend fun followOpening() {
        inboxRepository.opening.collectLatest { opening ->
            state.update { it.copy(opening = it.opening + opening) }

            while (pageJob?.isActive == true) pageJob?.join()

            state.update { it.copy(opening = opening) }
        }
    }

    private fun filter(unreadOnly: Boolean) {
        if (unreadOnly == state.value.unreadOnly) return
        loadedPages = 1
        state.update { it.copy(unreadOnly = unreadOnly, notifications = emptyList(), nextCursor = null) }
        load()
    }

    /** Only a reading the member [asked] for turns the wheel: a change heard of brings its rows silently. */
    private fun load(asked: Boolean = false) {
        pageJob?.cancel()

        val unreadOnly = state.value.unreadOnly
        state.update { it.copy(isLoading = true, isPulling = asked || it.isPulling && it.isLoading,
            isLoadingMore = false, error = null, pageError = null) }
        pageJob = viewModelScope.launch {
            when (val result = inboxRepository.firstPages(unreadOnly, loadedPages)) {
                is ApiResult.Error -> state.update { it.copy(isLoading = false, isPulling = false,
                    error = result.toUiText(),
                    offline = result.isConnectionFailure) }
                is ApiResult.Success -> {
                    val page = result.data.page
                    loadedPages = result.data.depth
                    state.update { it.copy(isLoading = false, isPulling = false, offline = false,
                        notifications = page.items, nextCursor = page.nextCursor, unreadCount = page.unreadCount) }
                }
            }
        }
    }

    private fun loadMore() {
        val current = state.value
        val cursor = current.nextCursor ?: return

        if (current.isLoading || current.isLoadingMore) return
        state.update { it.copy(isLoadingMore = true, pageError = null) }

        pageJob = viewModelScope.launch {
            when (val result = inboxRepository.page(current.unreadOnly, cursor)) {
                is ApiResult.Success -> {
                    loadedPages++
                    state.update { it.copy(isLoadingMore = false, nextCursor = result.data.nextCursor,
                        notifications = (it.notifications + result.data.items).distinctBy { row -> row.id },
                        unreadCount = result.data.unreadCount) }
                }
                is ApiResult.Error -> state.update { it.copy(isLoadingMore = false,
                    pageError = result.toUiText()) }
            }
        }
    }

    /** The request leaves once the repository announces it answered, from here or from the list of requests. */
    private fun accept(notice: SocialNoticeResponse) {
        val member = notice.actorId ?: return

        if (notice.id in state.value.answering) return
        state.update { it.copy(answering = it.answering + notice.id) }

        viewModelScope.launch {
            answer(member, MemberCommand.Accept)
            state.update { it.copy(answering = it.answering - notice.id) }
        }
    }

    /** The request leaves at once, and the server hears of it when its notice ends without « Annuler ». */
    private fun refuse(notice: SocialNoticeResponse) {
        val member = notice.actorId ?: return

        if (notice.id in state.value.answering) return
        refusals.stage(notice.id, UiText.Resource(R.string.common_request_refused_message)) {
            answer(member, MemberCommand.Refuse)
        }
    }

    private suspend fun answer(member: Long, command: MemberCommand) {
        val result = relationships.change(member, command)

        if (result is ApiResult.Error) state.update { it.withMessage(result.toUiText()) }
    }

    private fun change(ids: Set<String>, read: Boolean) {
        val current = state.value

        if (current.readingAll) return

        val changed = current.notifications.filter { it.id in ids && it.read != read && it.id !in current.reading }

        if (changed.isNotEmpty()) write(changed.map { it.id }, read)
    }

    /** The lines of a group go in one write; null reads the whole inbox. */
    private fun write(ids: List<String>?, read: Boolean) {
        state.update {
            if (ids == null) it.copy(readingAll = true) else it.copy(reading = it.reading + ids.associateWith { read })
        }

        viewModelScope.launch {
            val result = withContext(NonCancellable) {
                receiptWrites.withLock {
                    if (ids == null || read) inboxRepository.acknowledge(ids) else inboxRepository.markUnread(ids)
                }
            }

            state.update { it.afterRead(ids?.toSet(), read, result) }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                InboxViewModel(container.inboxRepository, container.relationshipRepository)
            }
        }
    }
}
