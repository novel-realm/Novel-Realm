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
import com.novelrealm.mobile.core.data.composer.ComposerDraftStore
import com.novelrealm.mobile.core.data.composer.ComposerRepository
import com.novelrealm.mobile.core.data.composer.PostDraft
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The composer of the Fil. The draft is the device's, restored at the next opening and kept at each change, so that
 * neither a killed app nor a session that ends takes it; « Publier » hands it to the outbox, which sends it after the
 * composer closed. Opened on a failed post of the outbox, it changes that post where it waits and leaves the kept draft
 * alone. Nothing names a novel until the member picks one of the phone, which the outbox names by the server's ids when
 * the post leaves.
 */
internal class ComposerViewModel(
    private val saved: SavedStateHandle,
    private val composer: ComposerRepository,
    private val drafts: ComposerDraftStore,
    private val outbox: PostOutboxRepository,
    quotes: QuoteRepository,
    private val picks: CommunityPickRepository,
) : ViewModel() {
    private val route = saved.composerRoute()

    /** The failed post of the outbox this composer changes, if it opened on one that still waits. */
    private val editing: PostDraft? = route.outboxKey?.let(outbox::held)

    private val state = MutableStateFlow(ComposerUiState(editing ?: PostDraft()))
    private var publishing = false
    val uiState: StateFlow<ComposerUiState> = state.asStateFlow()
    private val pickers = ComposerPickers(viewModelScope, picks, quotes, uiState) { transform ->
        state.update(transform)
    }

    init {
        viewModelScope.launch { open() }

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
            ComposerAction.RemoveReview -> change { it.withoutReview() }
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
            ComposerAction.ClearMessage -> state.update { it.copy(message = null) }
            else -> Unit
        }
    }

    /**
     * Shows the failed post the composer opened on, else the draft kept, with the card or the review of the route
     * attached: once, so that a member who removed it does not find it again after Android killed the app. The queue of
     * the outbox is a file too, which the changes of its post reach off the main thread.
     */
    private suspend fun open() {
        val kept = editing ?: drafts.load() ?: PostDraft()

        state.update { it.copy(draft = kept, opened = true) }

        if (!saved.contains(ATTACHED)) route.attachment(picks)?.let { attach ->
            saved[ATTACHED] = true
            change(attach)
        }

        // An emptied post waits for the member to leave: they may be about to write it again.
        if (editing != null) state.map { it.draft }.distinctUntilChanged().drop(1).collect {
            outbox.offMain { state.value.draft.takeUnless { it.isEmpty || publishing }?.let(::update) }
        }
    }

    private fun change(transform: (PostDraft) -> PostDraft) {
        val before = state.value.draft
        val after = transform(before)

        if (!state.value.opened) return

        forget(before, after)
        state.update { it.copy(draft = after) }

        if (editing == null && !publishing) drafts.save(after)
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
            val notice = imagesNotice(unread = wanted.size - encoded.size, left = uris.size - wanted.size)

            change { it.withImages(encoded) }
            state.update { it.copy(encoding = false, message = notice) }
        }
    }

    // The queue is a file: it is written off the main thread, the composer closing once it is. The draft goes there and
    // then, so that a member who leaves at that moment does not find the post again.
    private fun publish() {
        val current = state.value

        if (!current.canPublish || publishing) return

        val draft = current.draft.leaving().copy(text = current.draft.text.trim())

        publishing = true
        viewModelScope.launch {
            val queued = mayPublish(current) && outbox.offMain {
                send(draft).also { taken -> if (taken && editing == null) drafts.published(current.draft) }
            }

            if (queued) {
                state.update { it.copy(closed = true) }
            } else {
                publishing = false
                change { it }
            }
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

        state.update {
            if (accepted) it.copy(context = it.context?.copy(termsAccepted = true))
            else it.copy(message = UiText.Resource(R.string.error_api_community_terms_required))
        }

        return accepted
    }

    override fun onCleared() {
        if (editing != null && !publishing) outbox.update(state.value.draft)
    }

    companion object {
        private const val ATTACHED = "composer-card-attached"
        private const val SEARCH_DELAY_MS = 300L

        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                val publishing = container.composer

                ComposerViewModel(createSavedStateHandle(), publishing.repository, publishing.openDraft(),
                    publishing.outbox, container.quoteRepository, container.communityBooks.picks)
            }
        }
    }
}

/** The route as the navigation stores it, its arguments named after its properties. */
private fun SavedStateHandle.composerRoute() = ComposerRoute(get<Long>(ComposerRoute::quoteId.name),
    get<String>(ComposerRoute::passage.name), get<String>(ComposerRoute::outboxKey.name),
    get<Long>(ComposerRoute::reviewId.name), get<String>(ComposerRoute::review.name))
