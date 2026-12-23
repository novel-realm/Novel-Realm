package com.novelrealm.mobile.core.data.readersearch

import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.mobile.core.data.account.followCommand
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.noticequeue.MemberFeedback
import com.novelrealm.mobile.core.ui.person.SuggestedReaders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Whose suggestions: the viewer's own when [profileId] is null, else the readers close to that profile. */
data class SuggestionSource(val limit: Int, val profileId: Long? = null)

/**
 * A short list of suggested readers that a panel or a carousel shows, whatever screen holds it: its owner's
 * ViewModel gives it its scope. A successful dismissal removes the reader from every suggestion list.
 */
class SuggestionDeck(private val source: SuggestionSource, private val relationships: RelationshipRepository,
    private val scope: CoroutineScope) {
    private val state = MutableStateFlow(SuggestedReaders())
    private val droppedDuringLoad = mutableSetOf<Long>()
    val uiState: StateFlow<SuggestedReaders> = state.asStateFlow()

    init {
        scope.launch { load() }
        scope.launch { relationships.relationChanges.collect { relate(it.memberId, it.relation) } }
        scope.launch { relationships.unsuggested.collect(::forget) }
    }

    /** Follows, unfollows or cancels the request, from the relation the suggestion shows. */
    fun follow(id: Long) {
        val command = state.value.rows.firstOrNull { it.member.id == id }?.member?.relation?.followCommand() ?: return

        if (id in state.value.busy) return
        state.update { it.copy(busy = it.busy + id) }

        scope.launch {
            val result = relationships.change(id, command)
            state.update { it.copy(busy = it.busy - id) }

            when (result) {
                is ApiResult.Success -> {
                    relate(id, result.data ?: MemberRelationStatus.NONE)
                    state.update { it.copy(touched = it.touched + id) }
                }
                is ApiResult.Error -> state.update {
                    it.copy(notices = it.notices + MemberFeedback(result))
                }
            }
        }
    }

    fun dismiss(id: Long) {
        if (id in state.value.busy || state.value.rows.none { it.member.id == id }) return

        state.update { it.copy(busy = it.busy + id) }
        scope.launch {
            val result = relationships.dismiss(id)

            state.update { current ->
                val ready = current.copy(busy = current.busy - id)

                when (result) {
                    is ApiResult.Success -> ready.copy(rows = ready.rows.filterNot { it.member.id == id },
                        touched = ready.touched + id)
                    is ApiResult.Error -> ready.copy(notices = ready.notices + MemberFeedback(result))
                }
            }
        }
    }

    fun resolve(noticeId: String) {
        state.update { current -> current.copy(notices = current.notices.filterNot { it.id == noticeId }) }
    }

    private suspend fun load() {
        val profile = source.profileId
        val result = if (profile == null) {
            when (val page = relationships.suggestions(null)) {
                is ApiResult.Success -> ApiResult.Success(page.data.items)
                is ApiResult.Error -> page
            }
        } else {
            relationships.similar(profile)
        }

        state.update {
            when (result) {
                is ApiResult.Success -> it.copy(rows = result.data
                    .filterNot { row -> row.member.id in droppedDuringLoad }.take(source.limit), loaded = true)
                is ApiResult.Error -> it.copy(loaded = true, failed = true)
            }
        }

        droppedDuringLoad.clear()
    }

    private fun forget(id: Long) {
        if (!state.value.loaded) droppedDuringLoad += id

        state.update { current -> current.copy(rows = current.rows.filterNot { it.member.id == id }) }
    }

    private fun relate(id: Long, relation: MemberRelationStatus) = state.update { current ->
        current.copy(rows = current.rows.map {
            if (it.member.id == id) it.copy(member = it.member.copy(relation = relation)) else it
        })
    }
}
