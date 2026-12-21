package com.novelrealm.mobile.feature.messages.sendto

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.messagecache.readOnly
import com.novelrealm.mobile.core.data.messages.ConversationRepository
import com.novelrealm.mobile.core.data.messages.Mailbox
import com.novelrealm.mobile.core.data.messages.MessageDirectoryRepository
import com.novelrealm.mobile.core.data.messages.MessageRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.ui.paging.NextPage
import com.novelrealm.mobile.core.ui.sendto.SendItem
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.messages.chrome.wording
import com.novelrealm.mobile.feature.messages.draft.MessageDraft
import java.util.UUID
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

/**
 * The « Envoyer » sheet: the people the item may go to, the pick, and the sending to each of them, which a failure
 * leaves open for a retry. It lives as long as the activity, so its snackbar outlives the sheet.
 */
internal class SendToViewModel(private val directory: MessageDirectoryRepository,
    private val conversationRepository: ConversationRepository, messageRepository: MessageRepository) : ViewModel() {
    private val state = MutableStateFlow(SendToUiState())
    val uiState: StateFlow<SendToUiState> = state
    private val delivery = SendDelivery(conversationRepository, messageRepository)
    private var search: Job? = null

    fun onAction(action: SendToAction) {
        when (action) {
            is SendToAction.Open -> open(action.item)
            is SendToAction.Search -> if (action.query != state.value.query) load(action.query)
            SendToAction.More -> more(retry = false)
            SendToAction.RetryMore -> more(retry = true)
            SendToAction.Retry -> load(state.value.query)
            is SendToAction.Toggle -> toggle(action.person)
            is SendToAction.Note -> note(action.text)
            SendToAction.Send -> if (state.value.canSend) send()
            SendToAction.Acknowledge -> state.update { it.copy(receipt = null) }
        }
    }

    private fun open(item: SendItem) {
        val current = state.value

        if (current.item != item || !current.sending) {
            state.value = SendToUiState(item = item, recents = current.recents, people = current.people)
        }

        loadRecents()
        load("")
    }

    private fun loadRecents() = viewModelScope.launch {
        val chats = conversationRepository.list(Mailbox.Inbox, limit = RECENT_COUNT).dataOrNull() ?: return@launch
        val recents = chats.items.filterNot { it.readOnly }
            .map { Recipient(it.member.id, it.member.pseudo, it.member.avatarUrl, it.id) }

        state.update { it.copy(recents = recents).withFreshPicks() }

        val details = recents.map { async { directory.candidate(it.id).dataOrNull() } }.awaitAll()
            .filterNotNull().associateBy { it.member.id }
        state.update { current ->
            val known = current.recents.map { row -> details[row.id]?.let { row.copy(reach = it.reach) } ?: row }

            current.copy(recents = known).withFreshPicks()
        }
    }

    /** People followed before typing; while typing, the conversations found first, then everyone else found. */
    private fun load(query: String) {
        search?.cancel()
        state.update {
            it.copy(query = query, people = emptyList(), nextPage = NextPage(), loading = true, error = null)
        }

        search = viewModelScope.launch {
            if (query.isNotBlank()) delay(SEARCH_DELAY)

            val chats = async { if (query.isBlank()) null else conversationRepository.list(Mailbox.Inbox, query) }

            val page = directory.candidates(query)
            ensureActive()

            when (page) {
                is ApiResult.Success -> {
                    val found = chats.await()?.dataOrNull()?.items.orEmpty()
                        .filterNot { it.readOnly }
                        .map { Recipient(it.member.id, it.member.pseudo, it.member.avatarUrl, it.id) }
                    val people = merged(found, page.data.items.map { it.recipient() })
                    state.update {
                        it.copy(people = people, nextPage = NextPage(page.data.nextCursor), loading = false)
                            .withFreshPicks()
                    }
                }
                is ApiResult.Error -> state.update { it.copy(loading = false, error = page.wording()) }
            }
        }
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
            val picked = if (person.id in it.pickedIds) it.picked.filterNot { row -> row.id == person.id }
                else it.picked + person

            it.copy(picked = picked, deliveries = it.deliveries - person.id)
        }
    }

    /** A note changed before it went takes a new client id, as the server keeps one text per id. */
    private fun note(text: String) = state.update { current ->
        current.copy(note = MessageDraft(text = text).withTextLimit().text, deliveries = current.deliveries.mapValues {
            if (it.value.textSent) it.value else it.value.copy(textKey = UUID.randomUUID())
        })
    }

    private fun send() {
        val current = state.value
        val item = current.item ?: return
        val parcel = SendParcel(item, current.note.trim())

        state.update { now ->
            now.copy(sending = true, deliveries = now.deliveries.mapValues { it.value.copy(error = null) })
        }

        viewModelScope.launch {
            current.picked.filterNot { current.sent(it) }.map { person ->
                async {
                    val from = state.value.deliveries[person.id] ?: Delivery()
                    val result = delivery.deliver(person, parcel, current.withText(person), from)
                    state.update { it.copy(deliveries = it.deliveries + (person.id to result)) }
                }
            }.awaitAll()

            state.update { it.finished() }
        }
    }

    companion object {
        val Factory = viewModelFactory { initializer {
            val container = appContainer()
            SendToViewModel(container.messageDirectoryRepository, container.conversationRepository,
                container.messageRepository)
        } }
    }
}

/** Everyone got the item: the sheet gives way to the receipt; else it stays, the failures marked. */
internal fun SendToUiState.finished(): SendToUiState {
    if (failed.isNotEmpty()) return copy(sending = false)

    val single = picked.singleOrNull()?.let { deliveries[it.id]?.conversationId }

    return copy(sending = false, receipt = SendReceipt(picked.size, single))
}

/** The people picked take the reach the lists learned of them since. */
internal fun SendToUiState.withFreshPicks(): SendToUiState {
    val known = (recents + people).filter { it.reach != null }.associateBy { it.id }

    return copy(picked = picked.map { person ->
        known[person.id]?.let { it.copy(conversationId = it.conversationId ?: person.conversationId) } ?: person
    })
}

/** The conversations found keep their place first, with the reach the people found say of them. */
internal fun merged(found: List<Recipient>, people: List<Recipient>): List<Recipient> {
    val byId = people.associateBy { it.id }
    val first = found.map { chat -> byId[chat.id]?.copy(conversationId = chat.conversationId) ?: chat }
    val listed = first.mapTo(mutableSetOf()) { it.id }

    return first + people.filterNot { it.id in listed }
}
