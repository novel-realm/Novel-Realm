package com.novelrealm.mobile.feature.reader.gif.picker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.GifPageResponse
import com.novelrealm.client.model.GifResponse
import com.novelrealm.mobile.core.data.discussion.GifFavoritesRepository
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.paging.NextPage
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Each keystroke restarts the wait, so only the query the reader stops on reaches the server. */
internal const val SEARCH_DEBOUNCE_MILLIS = 350L

/**
 * The state of the GIF picker. Each opening starts afresh on the trending GIFs, as the picker has nothing to leave
 * behind: the only result that counts is the GIF handed to the composer.
 */
class GifPickerViewModel(
    private val gifRepository: GifRepository,
    private val favoritesRepository: GifFavoritesRepository,
) : ViewModel() {

    private val browsing = MutableStateFlow(GifPickerUiState())
    private var pageJob: Job? = null
    private var nextPageJob: Job? = null

    private val favorites = favoritesRepository.favorites()

    val uiState: StateFlow<GifPickerUiState> = combine(browsing, favorites) { picker, cached ->
        picker.copy(favorites = cached)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, GifPickerUiState(favorites = favorites.value))

    fun onAction(action: GifPickerAction) {
        when (action) {
            GifPickerAction.Open -> open()
            GifPickerAction.Retry -> loadFirstPage(debounce = false)
            is GifPickerAction.ChangeQuery -> setQuery(action.query)
            is GifPickerAction.SelectShelf -> selectShelf(action.shelf)
            GifPickerAction.LoadMore -> loadMore(retry = false)
            GifPickerAction.RetryMore -> loadMore(retry = true)
            is GifPickerAction.ToggleFavorite -> toggleFavorite(action.gif)
            GifPickerAction.NoticeShown -> browsing.update { it.copy(notice = null) }
            // The panel hands it to the composer that opened the picker.
            is GifPickerAction.Pick -> Unit
        }
    }

    private fun open() {
        nextPageJob?.cancel()
        browsing.value = GifPickerUiState()
        loadFirstPage(debounce = false)
        viewModelScope.launch { favoritesRepository.sync() }
    }

    // The favourite shows at once; only a refusal of the server, which undoes it, says something.
    private fun toggleFavorite(gif: GifResponse) {
        viewModelScope.launch {
            val result = favoritesRepository.toggle(gif)

            if (result is ApiResult.Error) browsing.update { it.copy(notice = result.toUiText()) }
        }
    }

    /** Typing leaves the chips: emptying the field afterwards comes back to the trending GIFs. */
    private fun setQuery(query: String) {
        if (query == browsing.value.query) return

        nextPageJob?.cancel()
        browsing.update { picker ->
            val shelf = if (query.isNotBlank()) GifShelf.TRENDING else picker.shelf

            picker.copy(query = query, shelf = shelf, nextPage = NextPage())
        }

        if (!browsing.value.showingFavorites) {
            loadFirstPage(debounce = query.isNotBlank())
        }
    }

    private fun selectShelf(shelf: GifShelf) {
        val current = browsing.value

        if (current.selectedShelf == shelf) return

        nextPageJob?.cancel()
        browsing.update { it.copy(query = "", shelf = shelf, nextPage = NextPage()) }

        if (shelf == GifShelf.FAVORITES) {
            pageJob?.cancel()
            browsing.update { it.copy(loading = false) }
        } else {
            loadFirstPage(debounce = false)
        }
    }

    private fun loadMore(retry: Boolean) {
        val current = browsing.value

        if (current.loading || current.showingFavorites || !current.nextPage.canStart(retry)) return

        browsing.update { it.copy(nextPage = it.nextPage.started()) }
        nextPageJob = viewModelScope.launch {
            val result = fetchPage(current.searchTerm, current.nextPage.cursor)
            ensureActive()

            browsing.update { picker -> appendPage(picker, result) }
        }
    }

    private fun loadFirstPage(debounce: Boolean) {
        val term = browsing.value.searchTerm

        pageJob?.cancel()
        pageJob = viewModelScope.launch {
            if (debounce) delay(SEARCH_DEBOUNCE_MILLIS)

            browsing.update { it.copy(loading = true, error = null) }

            val result = fetchPage(term, position = null)
            ensureActive()

            browsing.update { picker -> replacePage(picker, result).copy(loading = false) }
        }
    }

    private suspend fun fetchPage(term: String, position: String?): ApiResult<GifPageResponse> =
        if (term.isNotBlank()) {
            gifRepository.search(term, cursor = position)
        } else {
            gifRepository.featured(cursor = position)
        }

    private fun replacePage(picker: GifPickerUiState, result: ApiResult<GifPageResponse>): GifPickerUiState =
        when (result) {
            is ApiResult.Success -> picker.copy(results = result.data.results, nextPage = NextPage(result.data.next))
            is ApiResult.Error -> picker.copy(error = result.toUiText())
        }

    private fun appendPage(picker: GifPickerUiState, result: ApiResult<GifPageResponse>): GifPickerUiState =
        when (result) {
            is ApiResult.Success -> picker.copy(
                results = (picker.results + result.data.results).distinctBy { it.id },
                nextPage = picker.nextPage.advanced(result.data.next),
            )
            is ApiResult.Error -> picker.copy(nextPage = picker.nextPage.failed(result.toUiText()))
        }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { GifPickerViewModel(appContainer().gifRepository, appContainer().gifFavoritesRepository) }
        }
    }
}
