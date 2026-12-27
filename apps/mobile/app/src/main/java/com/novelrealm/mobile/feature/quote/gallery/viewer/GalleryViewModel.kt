package com.novelrealm.mobile.feature.quote.gallery.viewer

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.cardprint.thumbnail.QuoteThumbnails
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.data.quotecard.CardMediaRepository
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.quote.gallery.export.GalleryExport
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The viewer of cards and images: the card shown and its neighbours are printed at the width of the screen, from the
 * design of their author, the others forgotten; an image loads itself. Sharing and downloading prepare the item at its
 * full size, every page of a long card included.
 */
internal class GalleryViewModel(handle: SavedStateHandle, media: CardMediaRepository) : ViewModel() {
    private val route = handle.toRoute<GalleryRoute>()
    private val thumbnails = QuoteThumbnails.create(media, route.account)
    private val export = GalleryExport(media, thumbnails)
    private val state = MutableStateFlow(GalleryUiState(bookRefJson.decodeFromString(ITEMS, route.items),
        route.index, route.account != null, route.origin))
    private val prints = mutableMapOf<Int, Job>()

    val uiState: StateFlow<GalleryUiState> = state.asStateFlow()

    init {
        readRatios()
    }

    fun onAction(action: GalleryAction) {
        when (action) {
            is GalleryAction.Show -> show(action.index, action.width)
            is GalleryAction.Refresh -> refresh(action.width)
            is GalleryAction.Run -> run(action.command, null)
            is GalleryAction.Document -> action.uri?.let { run(GalleryCommand.SAVE, it) }
            GalleryAction.Consumed -> state.update { it.copy(send = null, notice = null) }
            GalleryAction.Close -> Unit
        }
    }

    private fun show(index: Int, width: Int) {
        val kept = neighbours(index, state.value.items.size)

        prints.keys.filter { it !in kept }.forEach { prints.remove(it)?.cancel() }
        state.update { it.copy(index = index, prints = it.prints.filterKeys { key -> key in kept }) }
        kept.filter { it !in prints && it !in state.value.prints }.forEach { print(it, width) }
    }

    /** Prints the cards shown again, if any was, the old prints staying on screen until the new ones replace them. */
    private fun refresh(width: Int) {
        if (state.value.prints.isEmpty() && prints.isEmpty()) return

        prints.values.forEach(Job::cancel)
        prints.clear()
        readRatios()
        neighbours(state.value.index, state.value.items.size).forEach { print(it, width) }
    }

    /** The ratio of every card, for its place to wait for its print at the right size; again after La Forge. */
    private fun readRatios() {
        viewModelScope.launch {
            val requests = state.value.items.map { item ->
                (item as? GalleryItem.Card)?.let { GalleryExport.request(it, 0) }
            }

            val ratios = thumbnails.ratios(requests)

            state.update { it.copy(ratios = ratios) }
        }
    }

    private fun print(index: Int, width: Int) {
        val card = state.value.items[index] as? GalleryItem.Card ?: return

        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val print = thumbnails.print(GalleryExport.request(card, width))

            state.update { it.copy(prints = it.prints + (index to print)) }
            prints.remove(index)
        }

        prints[index] = job
        job.start()
    }

    /** Shares or downloads the item shown, one command at a time; the others belong to the screen. */
    private fun run(command: GalleryCommand, document: Uri?) {
        val item = state.value.current?.takeIf { state.value.busy == null } ?: return

        if (command != GalleryCommand.SHARE && command != GalleryCommand.SAVE) return

        state.update { it.copy(busy = command) }
        viewModelScope.launch {
            val done = if (command == GalleryCommand.SHARE) {
                export.share(item).also { send -> state.update { it.copy(send = send) } } != null
            } else {
                export.save(item, document)
            }

            state.update {
                if (done) it.copy(busy = null)
                else it.copy(busy = null, notice = failure(command), notices = it.notices + 1)
            }
        }
    }

    private fun failure(command: GalleryCommand): GalleryNotice =
        if (command == GalleryCommand.SAVE) GalleryNotice.SAVE_FAILED else GalleryNotice.SHARE_FAILED

    companion object {
        val Factory = viewModelFactory {
            initializer { GalleryViewModel(createSavedStateHandle(), appContainer().cardMediaRepository) }
        }
    }
}
