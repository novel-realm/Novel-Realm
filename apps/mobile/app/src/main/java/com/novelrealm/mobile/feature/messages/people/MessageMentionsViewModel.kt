package com.novelrealm.mobile.feature.messages.people

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MentionSuggestionResponse
import com.novelrealm.mobile.core.data.messages.MessageDirectoryRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.mention.activeMentionToken
import com.novelrealm.mobile.core.ui.mentionpicker.MentionAutocomplete
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import com.novelrealm.mobile.core.ui.mentionpicker.narrowSuggestions
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val SHOWN = 5

/** The people an « @ » of the composer suggests: the other member first, then the ones the reader follows. */
internal fun mentionSuggestions(peer: DirectMemberResponse, following: List<DirectMemberResponse>, query: String):
    List<MentionSuggestionResponse> {
    val people = (listOf(peer) + following).distinctBy { it.id }
        .map { MentionSuggestionResponse(it.avatarUrl, it.id, it.pseudo, null) }
    val narrowed = narrowSuggestions(people, query)
    val peerFirst = narrowed.sortedBy { it.id != peer.id }

    return peerFirst.take(SHOWN)
}

internal sealed interface MessageMentionsAction {
    /** The member writes [draft] to [peer], the caret at [caret]. */
    data class Write(val draft: String, val caret: Int, val peer: DirectMemberResponse) : MessageMentionsAction

    data class Dismiss(val draft: String, val caret: Int) : MessageMentionsAction

    /** A name was picked, the message left, or another text took the field. */
    data object Close : MessageMentionsAction
}

/** Whom the message being written may mention, suggested from the first letter after the « @ ». */
internal class MessageMentionsViewModel(private val directory: MessageDirectoryRepository) : ViewModel() {
    private val state = MutableStateFlow(MentionSuggestionsUiState.Closed)
    val uiState: StateFlow<MentionSuggestionsUiState> = state
    private var peer: DirectMemberResponse? = null
    private val mentions = MentionAutocomplete(::suggestions, viewModelScope, { peer },
        known = { peer, query -> mentionSuggestions(peer, emptyList(), query) }) { state.value = it }

    fun onAction(action: MessageMentionsAction) {
        when (action) {
            is MessageMentionsAction.Write -> {
                val named = activeMentionToken(action.draft, action.caret)?.query.orEmpty().isNotEmpty()
                peer = action.peer.takeIf { named }
                mentions.suggest(action.draft, action.caret)
            }
            is MessageMentionsAction.Dismiss -> mentions.dismiss(action.draft, action.caret)
            MessageMentionsAction.Close -> {
                mentions.forget()
                state.value = MentionSuggestionsUiState.Closed
            }
        }
    }

    private suspend fun suggestions(peer: DirectMemberResponse, query: String):
        ApiResult<List<MentionSuggestionResponse>> = when (val result = directory.following(query)) {
        is ApiResult.Success -> {
            val following = result.data.items.map {
                DirectMemberResponse(avatarUrl = it.avatarUrl, id = it.id, pseudo = it.pseudo)
            }

            ApiResult.Success(mentionSuggestions(peer, following, query))
        }
        is ApiResult.Error -> result
    }

    companion object {
        val Factory = viewModelFactory { initializer {
            MessageMentionsViewModel(appContainer().messageDirectoryRepository)
        } }
    }
}
