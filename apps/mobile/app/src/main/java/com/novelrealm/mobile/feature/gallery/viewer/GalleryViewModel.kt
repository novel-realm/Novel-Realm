package com.novelrealm.mobile.feature.gallery.viewer

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.gallery.export.GalleryExport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The images of a post. Sharing and downloading prepare the one shown at its full size, one at a time. */
internal class GalleryViewModel(handle: SavedStateHandle, media: CardMediaRepository) : ViewModel() {
    private val export = GalleryExport(media)
    private val state = MutableStateFlow(handle.toRoute<GalleryRoute>().run { GalleryUiState(shown(), index) })

    val uiState: StateFlow<GalleryUiState> = state.asStateFlow()

    fun onAction(action: GalleryAction) {
        when (action) {
            is GalleryAction.Show -> state.update { it.copy(index = action.index) }
            GalleryAction.Share -> run(GalleryTask.SHARE) { item ->
                export.share(listOf(item)).also { send -> state.update { it.copy(send = send) } } != null
            }
            is GalleryAction.Save -> run(GalleryTask.SAVE) { export.save(listOf(it), action.document) }
            GalleryAction.Consumed -> state.update { it.copy(send = null, notice = null) }
        }
    }

    private fun run(task: GalleryTask, work: suspend (GalleryItem) -> Boolean) {
        val item = state.value.current?.takeIf { state.value.busy == null } ?: return

        state.update { it.copy(busy = task) }
        viewModelScope.launch {
            val done = work(item)

            state.update {
                if (done) it.copy(busy = null) else it.copy(busy = null, notice = task, notices = it.notices + 1)
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { GalleryViewModel(createSavedStateHandle(), appContainer().cardMediaRepository) }
        }
    }
}
