package com.novelrealm.mobile.feature.messages.sendto

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.MessagingReach
import com.novelrealm.mobile.core.data.messagecache.readOnly
import com.novelrealm.mobile.core.data.messages.ConversationServices
import com.novelrealm.mobile.core.data.messages.Mailbox
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.ui.paging.NextPage
import com.novelrealm.mobile.core.ui.sendto.Recipient
import com.novelrealm.mobile.core.data.sendto.SendStart
import com.novelrealm.mobile.core.ui.sendto.merged
import com.novelrealm.mobile.core.ui.sendto.recipient
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.messages.chrome.wording
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val SEARCH_DELAY = 250L
private const val RECENT_COUNT = 8

/** Both sheets belong to one session. Choosing a destination keeps any recipient lookup in flight. */
internal class SendToViewModel(services: ConversationServices) : ViewModel() {
    private val directory = services.directory
    private val conversationRepository = services.conversations
    private val outbox = services.outbox
    private val state = MutableStateFlow(SendToUiState())
    val uiState: StateFlow<SendToUiState> = state
    private val delivery = SendDelivery(conversationRepository, outbox)
    private var search: Job? = null
    private var recentLoad: Job? = null
    internal val library = services.library?.create(viewModelScope) { message ->
        state.update { it.copy(receipts = it.receipts + SendReceipt(message, null, false)) }
    }

    fun onAction(action: SendToAction) {
        when (action) {
            is SendToAction.Open -> open(action)
            SendToAction.Close -> {
                recentLoad?.cancel()
                search?.cancel()
                state.update { it.reopened(item = null) }
            }
            is SendToAction.Search -> if (action.query != state.value.query) load(action.query)
            SendToAction.More -> more(retry = false)
            SendToAction.RetryMore -> more(retry = true)
            SendToAction.Retry -> load(state.value.query)
            is SendToAction.Toggle -> toggle(action.person)
            is SendToAction.Note -> changeNote { it.copy(note = action.text) }
            SendToAction.ToggleSpoiler -> changeNote { it.copy(spoiler = !it.spoiler) }
            SendToAction.Send -> send()
            is SendToAction.Acknowledge -> state.update {
                it.copy(receipts = it.receipts.filterNot { receipt -> receipt.id == action.id })
            }
        }
    }

    private fun changeNote(change: (SendToUiState) -> SendToUiState) {
        state.update { if (it.sending || it.done) it else change(it) }
    }

    private fun open(action: SendToAction.Open) {
        val current = state.value

        if (current.item == action.item && current.start == action.start) return

        if (current.item == action.item && current.start is SendStart.Destinations) {
            state.update { it.started(action.start) }

            return
        }

        recentLoad?.cancel()
        state.update { it.reopened(action.item).started(action.start, action.draft) }

        val firstPage = load(action.draft?.query.orEmpty())
        recentLoad = loadRecents(firstPage)
    }

    /** The conversations the device kept stand in for the recent ones until the server answers. */
    private fun loadRecents(firstPage: Job) = viewModelScope.launch {
        if (state.value.recents.isEmpty()) {
            val kept = conversationRepository.currentCache?.inbox()?.rows.orEmpty().recipients().take(RECENT_COUNT)

            ensureActive()
            state.update { if (it.recents.isEmpty()) it.copy(recents = kept) else it }
        }

        val chats = conversationRepository.list(Mailbox.Inbox, limit = RECENT_COUNT).dataOrNull() ?: return@launch
        ensureActive()

        val recents = chats.items.recipients()
        val closed = chats.items.filter { it.readOnly }.mapTo(mutableSetOf()) { it.member.id }

        state.update { it.copy(recents = recents, closed = closed).withFreshPicks() }

        // Show recent conversations immediately, then reuse permissions only from this search.
        firstPage.join()

        val people = state.value.takeIf { search == firstPage && it.error == null }?.people.orEmpty()
        val details = recents.map { row ->
            async {
                val reach = people.firstOrNull { it.id == row.id }?.reach
                    ?: directory.candidate(row.id).dataOrNull()?.reach

                row.copy(reach = reach ?: row.reach)
            }
        }.awaitAll()

        state.update { it.copy(recents = details).withFreshPicks() }
    }

    /** People followed before typing; while typing, the conversations found first, then everyone else found. */
    private fun load(query: String): Job {
        search?.cancel()
        state.update { it.searching(query) }

        return viewModelScope.launch {
            if (query.isNotBlank()) delay(SEARCH_DELAY)

            val chats = async { if (query.isBlank()) null else conversationRepository.list(Mailbox.Inbox, query) }

            val page = directory.candidates(query)
            ensureActive()

            when (page) {
                is ApiResult.Success -> {
                    val found = chats.await()?.dataOrNull()?.items.orEmpty().recipients()
                    val people = merged(found, page.data.items.map { it.recipient() })
                    state.update {
                        it.copy(found = query, people = people, nextPage = NextPage(page.data.nextCursor),
                            loading = false).withFreshPicks()
                    }
                }
                is ApiResult.Error -> state.update { it.searchFailed(page.wording()) }
            }
        }.also { search = it }
    }

    private fun more(retry: Boolean) {
        val current = state.value

        if (current.loading || !current.nextPage.canStart(retry)) return

        state.update { it.copy(nextPage = current.nextPage.started()) }
        search = viewModelScope.launch {
            val result = directory.candidates(current.query, current.nextPage.cursor)
            ensureActive()

            when (result) {
                is ApiResult.Error -> state.update { it.copy(nextPage = it.nextPage.failed(result.wording())) }
                is ApiResult.Success -> state.update { now ->
                    val rows = (now.people + result.data.items.map { it.recipient() }).distinctBy { it.id }

                    now.copy(people = rows, nextPage = now.nextPage.advanced(result.data.nextCursor)).withFreshPicks()
                }
            }
        }
    }

    private fun toggle(person: Recipient) {
        val current = state.value

        if (!person.enabled || current.sending || current.sent(person)) return

        state.update {
            it.copy(picked = if (person.id in it.pickedIds) it.picked.filterNot { row -> row.id == person.id }
                else it.picked + person).withFreshPicks()
        }
    }

    /** The parcel goes on once the sheet closed or opened on another item: each result says which parcel it is of. */
    private fun send() {
        val current = state.value
        val item = current.item?.takeIf { current.canSend } ?: return
        val draft = item.draft().copy(text = current.note.trim(), spoiler = current.spoiler)
        val parcel = SendParcel(draft, outbox.account)

        state.update { it.copy(parcel = parcel, deliveries = it.deliveries - it.failed.map { row -> row.id }.toSet()) }

        viewModelScope.launch {
            val results = current.picked.filterNot(current::sent).map { person ->
                async {
                    person.id to delivery.deliver(person, parcel, current.deliveries[person.id] ?: Delivery())
                }
            }.awaitAll().toMap()

            if (parcel.account == outbox.account) finish(parcel, current.picked, current.deliveries + results)
        }
    }

    private fun finish(parcel: SendParcel, people: List<Recipient>, deliveries: Map<Long, Delivery>) {
        val shown = state.value.parcel == parcel
        val refused = people.mapNotNull { deliveries[it.id] }.filter { it.error != null }

        if (shown) refused.forEach(delivery::takeBack)

        state.update { now ->
            if (shown && refused.isNotEmpty()) now.copy(parcel = null, deliveries = deliveries)
            else now.copy(parcel = now.parcel?.takeUnless { shown }, done = now.done || shown,
                receipts = now.receipts + receiptOf(people, deliveries))
        }
    }

    companion object {
        val Factory = viewModelFactory { initializer {
            SendToViewModel(appContainer().conversationServices)
        } }
    }
}

/** The people of the conversations that still take a message. */
private fun List<DirectConversationResponse>.recipients(): List<Recipient> = filterNot { it.readOnly }
    .map { Recipient(it.member.id, it.member.pseudo, it.member.avatarUrl, it.id, it.knownReach()) }

/** A request still waiting for its answer takes no other message: the phone knows it before the server says so. */
private fun DirectConversationResponse.knownReach(): MessagingReach? = when (status) {
    ConversationStatus.INCOMING_REQUEST, ConversationStatus.OUTGOING_REQUEST -> MessagingReach.PENDING
    else -> null
}
