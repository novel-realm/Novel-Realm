package com.novelrealm.mobile.feature.messages.conversation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.EventKind
import com.novelrealm.client.model.MessagingStreamResponse
import com.novelrealm.client.model.PreferencesRequest
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxRepository
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.messages.MessageDirectoryRepository
import com.novelrealm.mobile.core.data.messages.MessagingLiveRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.isTransient
import com.novelrealm.mobile.core.ui.gif.GifFavoriteSet
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.messages.chrome.wording
import com.novelrealm.mobile.feature.messages.draft.ConversationOutbox
import com.novelrealm.mobile.feature.messages.thread.ConversationAddress
import com.novelrealm.mobile.feature.messages.thread.ConversationCommands
import com.novelrealm.mobile.feature.messages.thread.ConversationHistory
import com.novelrealm.mobile.feature.messages.thread.ConversationSignals
import com.novelrealm.mobile.feature.messages.thread.ConversationUpdates
import com.novelrealm.mobile.feature.messages.thread.changeTo
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class ConversationViewModel(
    private val conversations: ConversationRepository,
    private val live: MessagingLiveRepository,
    messageOutbox: MessageOutboxRepository,
    private val directory: MessageDirectoryRepository,
    private val discussion: DiscussionComposerStore,
    saved: SavedStateHandle,
) : ViewModel() {
    private val state = MutableStateFlow(ConversationUiState())
    val uiState: StateFlow<ConversationUiState> = state.asStateFlow()
    private val updates = ConversationUpdates({ state.value }) { change -> state.update(change) }
    private val memberId: Long = saved["memberId"] ?: 0
    private val history = ConversationHistory(updates, conversations, messageOutbox.messages,
        ConversationAddress(saved["conversationId"] ?: 0, memberId))
    private val signals = ConversationSignals(updates, conversations, viewModelScope)
    private val outbox = ConversationOutbox(updates, messageOutbox, ::refresh)
    private val commands = ConversationCommands(updates, messageOutbox.messages, directory, outbox, viewModelScope)
    private var stream: Job? = null
    private val peerReads = Mutex()

    /** The visits of the screen, and the last one whose answers about the member came. */
    private var visit = 1
    private var answeredVisit = 0

    init {
        viewModelScope.launch {
            directory.me().dataOrNull()?.let { me ->
                val author = DirectMemberResponse(avatarUrl = me.avatarUrl, id = me.id, pseudo = me.pseudo)
                state.update { it.copy(author = author) }
            }

            val available = discussion.gifsAvailable()
            state.update { it.copy(gifAvailable = available) }
        }

        viewModelScope.launch { outbox.follow(state.mapNotNull { it.chat?.id }.first()) }

        viewModelScope.launch {
            discussion.gifFavorites().collect { favorites ->
                state.update { it.copy(gifFavorites = GifFavoriteSet(favorites)) }
            }
        }
    }

    fun onAction(action: ConversationAction) {
        when (action) {
            ConversationAction.Start -> start()
            ConversationAction.Stop -> stop()
            ConversationAction.Refresh -> viewModelScope.launch { refresh() }
            ConversationAction.Older -> viewModelScope.launch { history.older() }
            is ConversationAction.Read -> viewModelScope.launch { signals.read(action.id) }
            is ConversationAction.Decide -> decide(action.accept)
            is ConversationAction.JumpToReply -> viewModelScope.launch { history.reach(action.id) }
            is ConversationAction.ResolveNotice -> resolveNotice(action)
            is ConversationAction.ToggleGifFavorite ->
                discussion.toggleGifFavorite(action.gif) { refusal -> notify(refusal.wording()) }
            ConversationAction.AnchorOpened, ConversationAction.FieldFocused, ConversationAction.Jumped,
            ConversationAction.DeleteConversation, is ConversationAction.RevealTime ->
                state.update { it.settled(action) }
            else -> interact(action)
        }
    }

    private fun interact(action: ConversationAction) {
        when (action) {
            ConversationAction.Send -> viewModelScope.launch { signals.stopTyping(); outbox.send() }
            is ConversationAction.Retry -> outbox.retry(action.clientId)
            is ConversationAction.Rework -> outbox.rework(action.clientId)
            is ConversationAction.Text -> { outbox.compose(action); signals.typed() }
            is ConversationAction.Edit, is ConversationAction.Reply,
            is ConversationAction.Gif, is ConversationAction.Share,
            is ConversationAction.Mention, ConversationAction.CancelContext,
            ConversationAction.ClearAttachment -> outbox.compose(action)
            is ConversationAction.Mute -> preferences(PreferencesRequest(muted = action.value))
            is ConversationAction.Pin -> preferences(PreferencesRequest(pinned = action.value))
            is ConversationAction.Archive -> preferences(PreferencesRequest(archived = action.value))
            else -> viewModelScope.launch {
                commands.run(action)

                if (action is ConversationAction.React) state.value.chat?.let { chat ->
                    refresh(changeTo(chat.id, action.message.id))
                }
            }
        }
    }

    /** Only the deferred removals still offer an undo action. */
    private fun resolveNotice(action: ConversationAction.ResolveNotice) {
        val notice = state.value.notices.firstOrNull { it.id == action.id }

        if (notice == null) viewModelScope.launch { commands.run(action) }
        else state.update { it.copy(notices = it.notices - notice) }
    }

    private fun start() {
        visit++
        signals.resume()
        stream?.cancel()
        stream = viewModelScope.launch {
            history.cached()
            launch { refresh() }
            launch {
                live.bursts.collect { burst ->
                    val changes = burst.filterTo(mutableSetOf()) { it.concerns(state.value.chat?.id) }

                    if (changes.isNotEmpty()) refresh(changes)
                }
            }

            live.events.filter { it.kind == EventKind.TYPING && it.concerns(state.value.chat?.id) }
                .collect(signals::received)
        }
    }

    private fun stop() {
        stream?.cancel()
        signals.pause()
    }

    private suspend fun refresh(changes: Set<MessagingStreamResponse> = emptySet()) {
        history.refresh(changes)
        outbox.reconcile()
        loadPeer()
    }

    /**
     * The profile and the novels in common of the start card, and whether a message gets through: read once per visit
     * of the screen, as the member may follow or be followed meanwhile, and asked again until an answer comes. A member
     * who takes no messages is asked about at each refresh, for the field to come back as soon as they do.
     */
    private suspend fun loadPeer() = peerReads.withLock {
        val current = state.value
        val peer = current.chat?.member?.id ?: memberId.takeIf { current.closedToYou }
        val known = visit == answeredVisit && current.reach != null && !current.closedToYou

        if (current.readOnly) answeredVisit = 0
        else if (peer != null && !known) readPeer(peer, visit)
    }

    private suspend fun readPeer(peer: Long, asked: Int) {
        val profile = directory.profile(peer)
        profile.dataOrNull()?.let { read -> state.update { if (it.readOnly) it else it.copy(profile = read) } }

        val candidate = directory.candidate(peer)
        candidate.dataOrNull()?.let { read -> state.update { it.reached(read) } }

        if (profile.answered && candidate.answered) answeredVisit = asked
    }

    private fun decide(accept: Boolean) {
        val id = state.value.chat?.id ?: return

        if (!accept) state.update { it.copy(exit = ConversationExit.Refuse) }

        if (!accept || state.value.busy || state.value.readOnly) return

        state.update { it.copy(busy = true) }
        viewModelScope.launch {
            when (val result = conversations.decide(id, true)) {
                is ApiResult.Success -> {
                    refresh()
                    state.update { it.copy(focusField = true) }
                }
                is ApiResult.Error -> {
                    notify(result.wording())

                    if (result.code == HTTP_FORBIDDEN) refresh()
                }
            }

            state.update { it.copy(busy = false) }
        }
    }

    private fun preferences(change: PreferencesRequest) {
        val id = state.value.chat?.id ?: return

        viewModelScope.launch {
            when (val result = conversations.update(id, change)) {
                is ApiResult.Success -> state.update { it.copy(chat = result.data) }
                is ApiResult.Error -> notify(result.wording())
            }
        }
    }

    /** Only a failure for now is worth asking again. */
    private val ApiResult<*>.answered get() = this !is ApiResult.Error || !isTransient

    private fun notify(message: UiText) = state.update { it.copy(notices = it.notices + ConversationNotice(message)) }

    companion object {
        val Factory = viewModelFactory { initializer {
            val c = appContainer()
            val discussion = DiscussionComposerStore(c.userRepository, c.gifRepository, c.appScope,
                c.gifFavoritesRepository)

            ConversationViewModel(c.conversationRepository, c.messagingLiveRepository, c.messageOutbox,
                c.messageDirectoryRepository, discussion, createSavedStateHandle()).also { it.addCloseable(discussion) }
        } }
    }
}

/** An event of no conversation tells of a reconnection, after which any may have changed. */
private fun MessagingStreamResponse.concerns(chat: Long?): Boolean = conversationId == null || conversationId == chat
