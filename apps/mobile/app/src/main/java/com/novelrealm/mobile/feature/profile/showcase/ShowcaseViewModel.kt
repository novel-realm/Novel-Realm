package com.novelrealm.mobile.feature.profile.showcase

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.ShowcaseNovelResponse
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.communitypick.AwaitNovelLink
import com.novelrealm.mobile.core.data.communitypick.CommunityPickRepository
import com.novelrealm.mobile.core.data.communitypick.PickNovel
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The novels the library of the phone may list at most. */
private const val LIBRARY_LIMIT = 1_000L

/**
 * The novels a member shows on their profile, picked among those already shown and the library of the phone (decision
 * D13). A novel the server does not know yet is linked at once when picked, and joins the selection by its server id.
 */
class ShowcaseViewModel(
    private val memberId: Long,
    private val handle: SavedStateHandle,
    private val members: MemberRepository,
    private val picks: CommunityPickRepository,
    private val links: AwaitNovelLink,
) : ViewModel() {
    private val state = MutableStateFlow(ShowcaseUiState())
    val uiState: StateFlow<ShowcaseUiState> = state.asStateFlow()

    init {
        load()
    }

    fun onAction(action: ShowcaseAction) {
        when (action) {
            ShowcaseAction.Load -> load()
            is ShowcaseAction.Toggle -> toggle(action.id)
            is ShowcaseAction.Replace -> replace(action.outgoing, action.incoming)
            ShowcaseAction.Save -> save()
        }
    }

    private fun load() {
        viewModelScope.launch {
            when (val profile = members.profile(memberId)) {
                is ApiResult.Error -> state.update { it.copy(error = profile) }
                is ApiResult.Success -> loadBooks(profile.data.showcase)
            }
        }
    }

    private suspend fun loadBooks(chosen: List<ShowcaseNovelResponse>) {
        val original = chosen.map { it.id }
        val library = picks.novels("", LIBRARY_LIMIT).filter { it.favorite }.map(::showcaseBook)
        val books = chosen + library.filter { book -> chosen.none { it.id == book.id } }
        val selected = handle.get<LongArray>("chosen")?.filter { id -> books.any { it.id == id && id > 0 } }
            ?: original

        state.value = ShowcaseUiState(books, original, selected)
    }

    private fun toggle(id: Long) {
        val current = state.value

        if (current.saving || current.linking != null || current.books.orEmpty().none { it.id == id }) return

        when {
            id < 0 -> link(id) { linked -> toggle(linked) }
            id in current.selected -> select(current.selected - id)
            current.selected.size < MAX_SHOWCASE -> select(current.selected + id)
        }
    }

    private fun replace(outgoing: Long, incoming: Long) {
        val current = state.value

        if (current.linking != null || current.books.orEmpty().none { it.id == incoming }) return

        if (incoming < 0) return link(incoming) { linked -> replace(outgoing, linked) }

        select(current.selected.replacing(outgoing, incoming))
    }

    /**
     * Asks the server's id of the novel of the phone [localId], made negative, then hands it to [then] once the book
     * carries it.
     */
    private fun link(localId: Long, then: (Long) -> Unit) {
        state.update { it.copy(linking = localId, unlinked = null) }
        viewModelScope.launch {
            val answer = links.await(-localId)
            val serverId = answer.book?.serverNovelId

            state.update { current ->
                val books = current.books.orEmpty()
                val linked = when {
                    serverId == null -> books
                    books.any { it.id == serverId } -> books.filter { it.id != localId }
                    else -> books.map { if (it.id == localId) it.copy(id = serverId) else it }
                }

                current.copy(books = linked, linking = null, unlinked = answer.standing.takeIf { serverId == null })
            }

            serverId?.let(then)
        }
    }

    private fun select(selected: List<Long>) {
        if (state.value.saving) return

        handle["chosen"] = selected.toLongArray()
        state.update { it.copy(selected = selected, error = null) }
    }

    private fun save() {
        val current = state.value

        if (current.saving || current.saved || !current.hasChanges) return
        state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            when (val result = members.saveShowcase(current.selected)) {
                is ApiResult.Error -> state.update { it.copy(error = result, saving = false) }
                is ApiResult.Success -> state.update { it.copy(saved = true, saving = false) }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val handle = createSavedStateHandle()
                val books = appContainer().communityBooks

                ShowcaseViewModel(handle.toRoute<ShowcaseRoute>().userId, handle, appContainer().memberRepository,
                    books.picks, books.links)
            }
        }
    }
}

/** A novel of the library, by the server's id once the link lane gave it, else by its own id made negative. */
private fun showcaseBook(novel: PickNovel) = ShowcaseNovelResponse(author = novel.author.orEmpty(),
    coverImageUrl = novel.cover, id = novel.serverNovelId ?: -novel.novelId, novelRef = null, title = novel.title)
