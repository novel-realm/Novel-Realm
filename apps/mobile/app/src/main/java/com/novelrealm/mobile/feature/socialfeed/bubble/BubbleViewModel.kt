package com.novelrealm.mobile.feature.socialfeed.bubble

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.store.cards.card
import com.novelrealm.mobile.core.data.composer.ComposerDraftStore
import com.novelrealm.mobile.core.data.composer.ComposerRepository
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.composer.PostSources
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
import com.novelrealm.mobile.core.data.publication.PostEdits
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.CommunityTerms
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.mentionpicker.MentionAutocomplete
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One session owns the disc, the open draft and any failed post being corrected in its own outbox slot. */
internal class BubbleViewModel(
    private val composer: ComposerRepository,
    private val drafts: ComposerDraftStore,
    private val outbox: PostOutboxRepository,
    private val sources: PostSources,
) : ViewModel() {
    private val state = MutableStateFlow(BubbleUiState())
    val uiState: StateFlow<BubbleUiState> = state.asStateFlow()
    private val gifs by lazy {
        sources.picker(viewModelScope) { next -> state.update { it.copy(picker = next) } }
    }

    private val members = MentionAutocomplete({ _: Unit, query -> sources.suggest(query) }, viewModelScope,
        { Unit }) { next -> state.update { it.copy(suggestions = next) } }

    private var opening: Job? = null
    private var lastEdit: Job? = null

    private fun keepEdit(draft: PostDraft) {
        val previous = lastEdit
        lastEdit = viewModelScope.launch {
            previous?.join()
            outbox.offMain { update(draft) }
        }
    }

    private fun open(action: BubbleAction.Start) {
        if (action.owner != null && action.owner != drafts.owner) return

        if (state.value.active || state.value.encoding || state.value.publishing) return

        val entry = action.entry

        members.forget()
        state.value = BubbleUiState(active = true, author = sources.avatar(), full = action.full, entry = entry,
            owner = drafts.owner)
        opening = viewModelScope.launch {
            launch {
                val context = composer.context().dataOrNull()
                state.update { it.copy(context = context) }
            }

            launch {
                val me = composer.me()?.dataOrNull() ?: return@launch
                state.update { it.copy(author = AvatarIdentity(me.id, me.pseudo, me.avatarUrl)) }
            }

            var resume = entry
            val draft = when (entry) {
                BubbleNavigation.Feed -> drafts.load() ?: PostDraft()
                is BubbleNavigation.Shared -> drafts.shared(entry.key)
                is BubbleNavigation.Share -> {
                    val share = drafts.resumeShare(entry.start(sources))

                    // Restore the edited draft after process death without attaching its original card again.
                    resume = drafts.startShare(share)
                    share
                }
                is BubbleNavigation.Edit -> sources.edits.draft(entry.post, drafts)
                is BubbleNavigation.Outbox -> {
                    lastEdit?.join()
                    outbox.held(entry.key)
                }
            } ?: return@launch close()

            state.update { it.copy(draft = draft, ready = true, entry = resume, sheet = action.sheet) }
        }
    }

    fun onAction(action: BubbleAction) {
        val current = state.value

        when {
            action is BubbleAction.Start -> open(action)
            action == BubbleAction.Settled -> {
                if (!current.active && !current.encoding && !current.publishing) state.value = BubbleUiState()
            }
            !current.active || current.publishing -> return
            action == BubbleAction.Close -> close()
            action == BubbleAction.CancelEdit && current.editing -> {
                drafts.discardEdit()
                close()
            }
            current.ready -> edit(action, current)
        }
    }

    private fun edit(action: BubbleAction, current: BubbleUiState) {
        when (action) {
            is BubbleAction.Write -> {
                change { it.written(action) }

                if (action.mentions == null) members.suggest(action.text, action.caret)
            }

            is BubbleAction.Picker -> gifs.onAction(action.action)
            is BubbleAction.DismissSuggestions -> members.dismiss(current.draft.text, action.caret)
            is BubbleAction.AddImages -> addImages(action.uris)
            is BubbleAction.RemoveImage -> if (!current.editing) change { draft ->
                draft.copy(images = draft.images.filterIndexed { index, _ -> index != action.index })
            }
            is BubbleAction.Open -> state.update { it.copy(sheet = action.sheet) }
            is BubbleAction.Resize -> state.update { it.copy(full = action.full) }
            is BubbleAction.PickCard -> {
                state.update { it.copy(sheet = null) }
                viewModelScope.launch {
                    val card = DraftCard(action.quote.id, sources.card(action.quote))

                    change { state.value.attaching(card) }
                }
            }
            BubbleAction.Publish -> publish(current)
            BubbleAction.ClearMessage -> state.update { it.copy(message = null) }
            else -> {
                change { current.attaching(action) }
                state.update { it.copy(sheet = null) }
            }
        }
    }

    private fun close() {
        opening?.cancel()
        members.cancelSearch()

        val current = state.value

        if (current.entry is BubbleNavigation.Shared && current.draft.text.isBlank()) drafts.saveShare(null)

        if (current.correcting && current.draft.isEmpty) keepEdit(current.draft)

        state.update { it.copy(active = false, sheet = null, message = null) }
    }

    private fun change(transform: (PostDraft) -> PostDraft) {
        val current = state.value
        val draft = transform(current.draft)

        if (draft == current.draft) return

        state.update { it.copy(draft = draft) }

        // An emptied failed post waits for dismissal. The member may be about to type again.
        when {
            current.original != null -> drafts.keep(current.original, draft)
            current.entry is BubbleNavigation.Shared -> drafts.saveShare(draft)
            !current.correcting -> drafts.save(draft)
            !draft.isEmpty -> keepEdit(draft)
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
            val notice = imagesNotice(unread = wanted.size - encoded.size, left = uris.size - wanted.size)

            if (state.value.active || current.entry !is BubbleNavigation.Shared) change { it.withImages(encoded) }
            state.update { it.copy(encoding = false, message = notice) }
        }
    }

    private fun publish(current: BubbleUiState) {
        if (!current.canPublish) return

        state.update { it.copy(publishing = true) }
        viewModelScope.launch {
            if (!mayPublish(current)) state.update { it.copy(publishing = false) }
            else if (current.editing) saveEdit(current)
            else enqueue(current)
        }
    }

    private suspend fun enqueue(current: BubbleUiState) {
        val draft = current.draft.leaving().copy(text = current.draft.text.trim())

        if (current.correcting) lastEdit?.join()

        val queued = outbox.offMain {
            send(draft, drafts.owner).also { taken ->
                if (taken && current.entry is BubbleNavigation.Shared) drafts.saveShare(null)
                else if (taken && !current.correcting) drafts.published(current.draft)
            }
        }

        if (queued) {
            opening?.cancel()
            state.update { it.copy(active = false, publishing = false, published = true) }
        } else {
            state.update { it.copy(publishing = false, message = UiText.Resource(R.string.feed_queue_failed_message)) }
        }
    }

    private suspend fun saveEdit(current: BubbleUiState) {
        val post = checkNotNull(current.original)

        opening?.cancel()
        members.cancelSearch()
        state.update { it.copy(active = false, sheet = null, message = null) }

        val error = sources.edits.save(post, current.draft, drafts)

        state.update { it.copy(active = error != null, publishing = false, message = error) }
    }

    private suspend fun mayPublish(current: BubbleUiState): Boolean {
        if (current.context?.termsAccepted != false) return true

        val session = CommunityTerms.active
        val latest = composer.context().dataOrNull()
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

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                val graph = container.composer
                val session = container.sessionStore
                val books = container.communityBooks
                val discussion = DiscussionComposerStore(container.userRepository, container.gifRepository,
                    container.appScope, container.gifFavoritesRepository)
                val sources = PostSources(books.picks, {
                    val id = session.userId()
                    val face = container.ownAvatarStore.avatar.value.takeIf { id != null && it.accountId == id }

                    AvatarIdentity(id, face?.pseudo ?: session.pseudo.value, face?.url)
                }, container.relationshipRepository.postSuggestions,
                    discussion::gifPicker, PostEdits(graph.publications, books.opener::open, books.links::await),
                    container.cardStore::card)

                BubbleViewModel(graph.repository, graph.openDraft(), graph.outbox, sources)
            }
        }
    }
}

private suspend fun ComposerDraftStore.startShare(draft: PostDraft): BubbleNavigation.Entry {
    if (load() == null) {
        save(draft)

        return BubbleNavigation.Feed
    }

    saveShare(draft)

    return BubbleNavigation.Shared(draft.key)
}
