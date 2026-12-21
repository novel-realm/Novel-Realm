package com.novelrealm.mobile.feature.socialfeed.composer

import com.novelrealm.mobile.core.network.CommunityTerms
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.communitypick.CommunityPickRepository
import com.novelrealm.mobile.core.data.composer.ComposerRepository
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.composer.PostDraftStore
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.R
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.socialfeed.composertools.ComposerPickers
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The composer of the Fil. The draft is the device's, restored at the next opening and saved when the screen leaves;
 * « Publier » hands it to the outbox, which sends it after the composer closed. Opened on a failed post of the
 * outbox, it changes that post where it waits and leaves the kept draft alone. Nothing names a novel until the member
 * picks one of the phone, which the outbox names by the server's ids when the post leaves.
 */
internal class ComposerViewModel(
    saved: SavedStateHandle,
    private val composer: ComposerRepository,
    private val drafts: PostDraftStore,
    private val outbox: PostOutboxRepository,
    quotes: QuoteRepository,
    picks: CommunityPickRepository,
) : ViewModel() {
    private val route = saved.composerRoute()

    /** The failed post of the outbox this composer changes, if it opened on one that still waits. */
    private val editing: String? = route.outboxKey?.takeIf { outbox.held(it) != null }

    private val state = MutableStateFlow(ComposerUiState(opening(route)))
    private var publishing = false
    val uiState: StateFlow<ComposerUiState> = state.asStateFlow()
    private val pickers = ComposerPickers(viewModelScope, picks, quotes, uiState) { transform ->
        state.update(transform)
    }

    init {
        viewModelScope.launch {
            val context = (composer.context() as? ApiResult.Success)?.data

            state.update { it.copy(context = context, loaded = true) }
        }

        viewModelScope.launch {
            (composer.me() as? ApiResult.Success)?.let { me -> state.update { it.copy(me = me.data) } }
        }
    }

    fun onAction(action: ComposerAction) {
        when (action) {
            is ComposerAction.Write -> change { it.copy(text = action.text) }
            is ComposerAction.AddImages -> addImages(action.uris)
            is ComposerAction.RemoveImage -> change { draft ->
                draft.copy(images = draft.images.filterIndexed { index, _ -> index != action.index })
            }
            is ComposerAction.PickCard -> pick { it.withCard(action.quote.id, CardPassage.from(action.quote)) }
            ComposerAction.RemoveCard -> change { it.withoutCard() }
            is ComposerAction.PickBook -> pick { it.withBook(action.novel) }
            ComposerAction.RemoveBook -> change { it.copy(book = null) }
            is ComposerAction.PickChapter -> pick { it.withChapter(action.chapter) }
            ComposerAction.ToggleSpoiler -> change { it.copy(spoiler = !it.spoiler) }
            else -> command(action)
        }
    }

    private fun command(action: ComposerAction) {
        when (action) {
            is ComposerAction.Open -> pickers.open(action.sheet)
            is ComposerAction.SearchNovels -> {
                state.update { it.copy(query = action.query) }
                pickers.searchNovels(action.query, SEARCH_DELAY_MS)
            }
            ComposerAction.Publish -> publish()
            ComposerAction.Save -> save()
            ComposerAction.ClearMessage -> state.update { it.copy(message = null) }
            else -> Unit
        }
    }

    /**
     * The draft the composer opens on: the failed post it was opened on, else the one kept, with the card La Forge
     * sends attached.
     */
    private fun opening(route: ComposerRoute): PostDraft {
        val kept = editing?.let(outbox::held) ?: drafts.load()
        val (quoteId, passage) = route.card ?: return kept ?: PostDraft()
        val saved = kept ?: PostDraft()

        return saved.withCard(quoteId, passage).also { forget(saved, it) }
    }

    private fun change(transform: (PostDraft) -> PostDraft) {
        val before = state.value.draft
        val after = transform(before)

        forget(before, after)
        state.update { it.copy(draft = after) }
    }

    private fun pick(transform: (PostDraft) -> PostDraft) {
        change(transform)
        state.update { it.copy(sheet = null) }
    }

    /**
     * The images a change left out are deleted from the device; those of a failed post go once the outbox keeps the
     * change, as its queue still names them until then.
     */
    private fun forget(before: PostDraft, after: PostDraft) {
        if (editing == null) (before.images - after.images.toSet()).forEach { File(it.path).delete() }
    }

    private fun save() {
        val current = state.value

        when {
            current.closed -> Unit
            editing != null -> outbox.update(current.draft)
            else -> drafts.save(current.draft)
        }
    }

    private fun addImages(uris: List<Uri>) {
        val current = state.value

        if (!current.imagesAllowed) {
            state.update { it.copy(message = UiText.Resource(R.string.feed_image_account_limit_message)) }

            return
        }

        if (!current.canAddImages || uris.isEmpty()) return

        state.update { it.copy(encoding = true) }
        viewModelScope.launch {
            val wanted = uris.take(PostDraft.MAX_IMAGES - current.draft.images.size)
            val encoded = wanted.mapNotNull { composer.encodeImage(it) }
            val failed = UiText.Resource(R.string.feed_image_read_failed_message).takeIf { encoded.size < wanted.size }

            change { it.withImages(encoded) }
            state.update { it.copy(encoding = false, message = failed) }
        }
    }

    // The queue and the draft are files: they are written off the main thread, the composer closing once they are.
    private fun publish() {
        val current = state.value

        if (!current.canPublish || publishing) return

        val draft = current.draft.copy(text = current.draft.text.trim())

        publishing = true
        viewModelScope.launch {
            if (!mayPublish(current)) {
                publishing = false

                return@launch
            }

            val queued = outbox.publish(draft) {
                if (editing == null) drafts.discard(current.draft, keepImages = true)
            }

            publishing = false

            if (queued) state.update { it.copy(closed = true) }
        }
    }

    private suspend fun mayPublish(current: ComposerUiState): Boolean {
        if (current.context?.termsAccepted != false) return true

        val session = CommunityTerms.active
        val latest = (composer.context() as? ApiResult.Success)?.data
        val accepted = when {
            session == null || session !== CommunityTerms.active -> false
            latest?.termsAccepted == true -> true
            else -> session.ask()
        }

        if (accepted) state.update { it.copy(context = it.context?.copy(termsAccepted = true)) }

        return accepted
    }

    override fun onCleared() {
        onAction(ComposerAction.Save)
    }

    companion object {
        private const val SEARCH_DELAY_MS = 300L

        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                val publishing = container.composer

                ComposerViewModel(createSavedStateHandle(), publishing.repository, publishing.drafts, publishing.outbox,
                    container.quoteRepository, container.communityBooks.picks)
            }
        }
    }
}

/** The route as the navigation stores it, its arguments named after its properties. */
private fun SavedStateHandle.composerRoute() = ComposerRoute(get<Long>(ComposerRoute::quoteId.name),
    get<String>(ComposerRoute::passage.name), get<String>(ComposerRoute::outboxKey.name))
