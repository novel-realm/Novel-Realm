package com.novelrealm.mobile.feature.socialfeed.likes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.likes.LikesRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isGone
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class LikesViewModel(handle: SavedStateHandle, private val likes: LikesRepository) : ViewModel() {
    private val heart = PressedHeart.from(handle)
    private val state = MutableStateFlow(LikesUiState(heart.count))
    val uiState: StateFlow<LikesUiState> = state.asStateFlow()
    private var polling: Job? = null

    init {
        read(retry = false)
    }

    fun onAction(action: LikesAction) {
        when (action) {
            LikesAction.More -> read(retry = false)
            LikesAction.Retry -> read(retry = true)
            LikesAction.Poll -> poll()
        }
    }

    private fun read(retry: Boolean) {
        val next = state.value.next
        val page = next.cursor?.toIntOrNull()

        if (page == null || !next.canStart(retry)) return

        polling?.cancel()
        state.update { it.copy(next = next.started()) }
        viewModelScope.launch {
            val read = likes.page(heart.target, page, heart.revealed)

            state.update { it.after(read) }
        }
    }

    /** Reads the members shown again and replaces them at once: a page says nothing of the hearts taken back. */
    private fun poll() {
        val shown = state.value

        if (shown.members == null || shown.next.loading) return

        polling?.cancel()
        polling = viewModelScope.launch {
            var fresh = LikesUiState(shown.total)

            do {
                val read = likes.page(heart.target, fresh.next.cursor?.toIntOrNull() ?: break, heart.revealed)

                if (read is ApiResult.Error) {
                    if (read.isGone) state.update { it.copy(gone = true) }

                    return@launch
                }

                fresh = fresh.after(read)
            } while (fresh.members.orEmpty().size < shown.members.size)

            state.value = fresh
        }
    }

    companion object {
        fun factory(heart: PressedHeart) = viewModelFactory {
            initializer {
                LikesViewModel(heart.savedIn(createSavedStateHandle()), appContainer().composer.likes)
            }
        }
    }
}
