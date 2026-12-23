package com.novelrealm.mobile.feature.member.lists

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.account.MemberListTab
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.account.Restriction
import com.novelrealm.mobile.core.data.account.followCommand
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.data.readersearch.SuggestionDeck
import com.novelrealm.mobile.core.data.readersearch.SuggestionSource
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.ui.noticequeue.DeferredCommits
import com.novelrealm.mobile.core.ui.noticequeue.MemberFeedback
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_NOT_FOUND

private const val FILTER_DELAY = 250L
private const val SUGGESTIONS = 8

/** Whose list a page shows; the key of its ViewModel, one per member and tab. */
internal data class MemberListPage(val memberId: Long, val tab: MemberListTab, val owner: Boolean) {
    val key: String get() = "member-list-$memberId-$tab"

    fun savedIn(handle: SavedStateHandle) = handle.apply {
        set(MEMBER, memberId)
        set(TAB, tab.name)
        set(OWNER, owner)
    }

    companion object {
        const val MEMBER = "memberId"
        const val TAB = "tab"
        const val OWNER = "owner"
    }
}

/**
 * One tab of the member lists, read page by page. A follow flips the row's pill and keeps the row; removing a
 * follower or refusing a request takes the row away at once and reaches the server only when the notice ends without
 * Undo, even once the page is gone.
 */
class MemberListViewModel(handle: SavedStateHandle, private val relationships: RelationshipRepository,
    session: SessionStore) : ViewModel() {
    private val memberId: Long = handle[MemberListPage.MEMBER] ?: 0L
    private val tab = MemberListTab.valueOf(handle[MemberListPage.TAB] ?: MemberListTab.Followers.name)
    private val owner: Boolean = handle[MemberListPage.OWNER] ?: false
    private val state = MutableStateFlow(MemberListUiState(ownerPseudo = session.pseudo.value))
    private val removals = DeferredCommits<ListRemoval>(viewModelScope) { pending ->
        state.update { current -> current.copy(removals = pending.map { commit ->
            val row = current.page.rows.firstOrNull { it.id == commit.key.memberId }
            val message = if (commit.key.command == MemberCommand.Refuse) {
                UiText.Resource(R.string.common_request_refused_message)
            } else {
                UiText.Resource(R.string.member_follower_removed_message, listOf(row?.pseudo.orEmpty()))
            }

            commit.copy(notice = commit.notice.copy(message = message,
                actionLabel = UiText.Resource(R.string.common_undo)))
        }) }
    }

    private val deck = if (owner && tab == MemberListTab.Following) {
        SuggestionDeck(SuggestionSource(SUGGESTIONS), relationships, viewModelScope)
    } else {
        null
    }

    val uiState: StateFlow<MemberListUiState> = combine(state, deck?.uiState ?: flowOf(null)) { list, suggested ->
        list.copy(suggestions = suggested)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, state.value)

    private var read: Job? = null
    private var summaryRead: Job? = null
    private val mutesDuringLoad = mutableMapOf<Long, Boolean>()

    init {
        load(first = true, debounce = false)

        if (tab == MemberListTab.Received || tab == MemberListTab.Sent) summary()
        viewModelScope.launch {
            relationships.relationChanges.collect { state.update { s -> s.withRelation(it.memberId, it.relation) } }
        }

        if (tab == MemberListTab.Received) viewModelScope.launch {
            relationships.answeredRequests.collect { id ->
                state.update { it.without(id).answered() }
                summary()
            }
        }

        viewModelScope.launch { relationships.unavailableProfiles.collect(::forget) }
        viewModelScope.launch {
            relationships.restrictionChanges.filter { it.restriction == Restriction.Mute }.collect { change ->
                if (state.value.page.loading) mutesDuringLoad[change.memberId] = change.active
                state.update { it.withMutes(mapOf(change.memberId to change.active)) }
            }
        }
    }

    private fun forget(id: Long) {
        if (id == memberId && !owner) {
            read?.cancel()
            state.update { it.withRows(emptyList()).copy(privateList = true) }

            return
        }

        state.update { it.copy(page = it.page.without(id) { member -> member.id }, summary = null) }

        if (owner && tab != MemberListTab.Following) summary()
    }

    fun onAction(action: MemberListAction) {
        when (action) {
            MemberListAction.Refresh -> {
                state.update { it.copy(refreshing = true) }
                load(first = true, debounce = false)
            }
            MemberListAction.Retry -> load(first = state.value.page.rows.isEmpty(), debounce = false)
            MemberListAction.More -> if (!state.value.page.loading) load(first = false, debounce = false)
            MemberListAction.RefreshSummary -> summary()
            is MemberListAction.Filter -> filter(action.query)
            is MemberListAction.Follow -> follow(action.memberId)
            is MemberListAction.Answer -> answer(action)
            is MemberListAction.RemoveFollower -> defer(action.memberId, MemberCommand.RemoveFollower)
            is MemberListAction.Mute -> mute(action)
            is MemberListAction.NoticeHandled -> resolve(action)
            is MemberListAction.SuggestionFailed -> {
                state.update { it.copy(notices = it.notices + action.feedback) }
                deck?.resolve(action.feedback.id)
            }
            else -> deck?.handle(action)
        }
    }

    /** Takes the row away at once; [command] reaches the server once its notice ends, or once the page is gone. */
    private fun defer(id: Long, command: MemberCommand) {
        if (state.value.page.rows.none { it.id == id }) return

        removals.stage(ListRemoval(id, command), "") {
            when (val result = relationships.change(id, command)) {
                is ApiResult.Success -> state.update { it.without(id) }
                is ApiResult.Error -> state.update {
                    it.copy(notices = it.notices + MemberFeedback(result))
                }
            }

            summary()
        }
    }

    private fun filter(query: String) {
        if (query == state.value.query) return
        state.update { it.copy(query = query) }
        load(first = true, debounce = true)
    }

    private fun load(first: Boolean, debounce: Boolean) {
        val cursor = if (first) null else state.value.page.cursor ?: return
        val query = state.value.query.trim()
        read?.cancel()
        mutesDuringLoad.clear()
        state.update { it.copy(page = it.page.started(first)) }

        read = viewModelScope.launch {
            if (debounce) delay(FILTER_DELAY)

            val result = relationships.readers(tab, memberId, query, cursor)
            state.update { current ->
                when (result) {
                    is ApiResult.Success -> current.copy(found = query, refreshing = false, privateList = false,
                        page = current.page.arrived(result.data.items, result.data.nextCursor, first) { it.id })
                        .withMutes(mutesDuringLoad)
                    is ApiResult.Error -> current.copy(found = query, refreshing = false,
                        page = current.page.failed(result, first).kept(query == current.found),
                        privateList = result.code == HTTP_FORBIDDEN || result.code == HTTP_NOT_FOUND)
                }
            }
        }
    }

    private fun summary() {
        summaryRead?.cancel()
        summaryRead = viewModelScope.launch {
            val result = relationships.requestSummary()

            if (result is ApiResult.Success) state.update { it.copy(summary = result.data) }
        }
    }

    private fun follow(id: Long) {
        val command = state.value.page.rows.firstOrNull { it.id == id }?.relation?.followCommand() ?: return

        run(id, command) { relation -> state.update { it.withRelation(id, relation ?: MemberRelationStatus.NONE) } }
    }

    private fun answer(action: MemberListAction.Answer) {
        if (!action.accept) return defer(action.memberId, MemberCommand.Refuse)

        if (state.value.page.rows.any { it.id == action.memberId }) run(action.memberId, MemberCommand.Accept) {}
    }

    private fun mute(action: MemberListAction.Mute) {
        if (state.value.page.rows.none { it.id == action.memberId }) return

        run(action.memberId, if (action.muted) MemberCommand.Mute else MemberCommand.Unmute) {}
    }

    private fun run(id: Long, command: MemberCommand, done: (MemberRelationStatus?) -> Unit) {
        if (id in state.value.busy) return
        state.update { it.copy(busy = it.busy + id) }

        viewModelScope.launch {
            val result = relationships.change(id, command)
            state.update { it.copy(busy = it.busy - id) }

            when (result) {
                is ApiResult.Success -> done(result.data)
                is ApiResult.Error -> state.update {
                    it.copy(notices = it.notices + MemberFeedback(result))
                }
            }
        }
    }

    private fun resolve(action: MemberListAction.NoticeHandled) {
        if (removals.resolve(action.id, action.undo)) return

        state.update { current -> current.copy(notices = current.notices.filterNot { it.id == action.id }) }
    }

    companion object {
        internal fun factory(page: MemberListPage) = viewModelFactory {
            initializer {
                val container = appContainer()
                MemberListViewModel(page.savedIn(createSavedStateHandle()), container.relationshipRepository,
                    container.sessionStore)
            }
        }
    }
}

private fun SuggestionDeck.handle(action: MemberListAction) {
    when (action) {
        is MemberListAction.FollowSuggestion -> follow(action.memberId)
        is MemberListAction.DismissSuggestion -> dismiss(action.memberId)
        else -> Unit
    }
}
