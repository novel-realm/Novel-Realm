package com.novelrealm.mobile.feature.member.search

import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.readersearch.RecentReader
import com.novelrealm.mobile.core.data.readersearch.RecentReaderStore
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.core.data.account.followCommand
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val SEARCH_DELAY = 250L

class ReaderSearchViewModel(private val handle: SavedStateHandle, private val relationships: RelationshipRepository,
    private val recents: RecentReaderStore) : ViewModel() {
    private val state = MutableStateFlow(ReaderSearchUiState(query = handle["query"] ?: "", recents = recents.read()))
    val uiState: StateFlow<ReaderSearchUiState> = state.asStateFlow()
    private var results: Job? = null
    private var suggestions: Job? = null

    init {
        loadSuggestions(first = true)

        if (!state.value.idle) loadResults(first = true, debounce = false)
        viewModelScope.launch {
            relationships.relationChanges.collect { change ->
                state.update { it.withRelation(change.memberId, change.relation) }
            }
        }

        viewModelScope.launch { relationships.unsuggested.collect { id -> state.update { it.withoutSuggestion(id) } } }
        viewModelScope.launch {
            relationships.unavailableProfiles.collect { id -> state.update { it.withoutProfile(id) } }
        }
    }

    fun onAction(action: ReaderSearchAction) {
        when (action) {
            is ReaderSearchAction.Query -> type(action.text)
            ReaderSearchAction.Refresh -> reload(refreshing = true)
            ReaderSearchAction.Retry -> reload(refreshing = false)
            ReaderSearchAction.More -> more()
            is ReaderSearchAction.Follow -> follow(action.memberId)
            is ReaderSearchAction.Opened -> state.update { it.copy(recents = recents.remember(
                RecentReader(action.person.id, action.person.pseudo, action.person.avatarUrl))) }
            is ReaderSearchAction.Dismiss -> dismiss(action.memberId)
            is ReaderSearchAction.ForgetRecent -> state.update { it.copy(recents = recents.forget(action.memberId)) }
            ReaderSearchAction.ClearRecents -> clearRecents()
            is ReaderSearchAction.NoticeHandled -> resolve(action)
        }
    }

    private fun type(text: String) {
        if (text == state.value.query) return
        handle["query"] = text
        state.update { it.copy(query = text) }

        if (text.isBlank()) {
            results?.cancel()
            state.update { it.copy(results = it.results.copy(rows = emptyList(), loading = false, loaded = false)) }
        } else {
            loadResults(first = true, debounce = true)
        }
    }

    private fun reload(refreshing: Boolean) {
        state.update { it.copy(refreshing = refreshing) }

        if (state.value.idle) loadSuggestions(first = true) else loadResults(first = true, debounce = false)
    }

    private fun more() {
        val current = state.value

        if (current.idle && !current.suggestions.loading) loadSuggestions(first = false)

        if (!current.idle && !current.results.loading) loadResults(first = false, debounce = false)
    }

    private fun loadResults(first: Boolean, debounce: Boolean) {
        val query = state.value.query.trim()
        val cursor = if (first) null else state.value.results.cursor ?: return
        results?.cancel()
        state.update { it.copy(results = it.results.started(first)) }

        results = viewModelScope.launch {
            if (debounce) delay(SEARCH_DELAY)

            val result = relationships.search(query, cursor)
            state.update { current ->
                val page = when (result) {
                    is ApiResult.Success ->
                        current.results.arrived(result.data.items, result.data.nextCursor, first) { it.id }
                    is ApiResult.Error -> current.results.failed(result, first).kept(query == current.found)
                }

                current.copy(results = page, found = query, refreshing = false)
            }
        }
    }

    private fun loadSuggestions(first: Boolean) {
        val cursor = if (first) null else state.value.suggestions.following() ?: return
        suggestions?.cancel()
        state.update { it.copy(suggestions = it.suggestions.started(first)) }

        suggestions = viewModelScope.launch {
            val result = relationships.suggestions(cursor)
            state.update { current ->
                val page = when (result) {
                    is ApiResult.Success -> current.suggestions.arrived(result.data.items, result.data.nextCursor,
                        first) { it.member.id }
                    is ApiResult.Error -> current.suggestions.failed(result, first)
                }

                current.copy(suggestions = page, refreshing = false)
            }
        }
    }

    private fun follow(id: Long) {
        val command = state.value.member(id)?.relation?.followCommand()

        if (command == null || id in state.value.busy) return
        state.update { it.copy(busy = it.busy + id) }
        viewModelScope.launch {
            when (val result = relationships.change(id, command)) {
                is ApiResult.Error -> state.update { it.copy(busy = it.busy - id,
                    notices = it.notices + ReaderNotice(result.toUiText())) }
                is ApiResult.Success -> state.update {
                    val relation = result.data ?: MemberRelationStatus.NONE
                    it.withRelation(id, relation).copy(busy = it.busy - id)
                }
            }
        }
    }

    private fun dismiss(id: Long) {
        if (id in state.value.busy || state.value.suggestions.rows.none { it.member.id == id }) return
        state.update { it.copy(busy = it.busy + id) }

        viewModelScope.launch {
            val result = relationships.dismiss(id)

            state.update { current ->
                val ready = current.copy(busy = current.busy - id)

                when (result) {
                    is ApiResult.Success -> ready.withoutSuggestion(id)
                    is ApiResult.Error -> ready.copy(notices = ready.notices + ReaderNotice(result.toUiText()))
                }
            }
        }
    }

    private fun clearRecents() {
        val cleared = recents.clear()

        if (cleared.isEmpty()) return

        val notice = ReaderNotice(UiText.Resource(R.string.ui_reader_recents_cleared_message), cleared)
        state.update { it.copy(recents = emptyList(), notices = it.notices + notice) }
    }

    private fun resolve(action: ReaderSearchAction.NoticeHandled) {
        val notice = state.value.notices.firstOrNull { it.id == action.id } ?: return
        state.update { it.copy(notices = it.notices - notice) }

        if (action.undo && notice.cleared.isNotEmpty()) {
            val restored = recents.restore(notice.cleared)
            state.update { it.copy(recents = restored) }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                ReaderSearchViewModel(createSavedStateHandle(), container.relationshipRepository,
                    container.recentReaderStore())
            }
        }
    }
}
