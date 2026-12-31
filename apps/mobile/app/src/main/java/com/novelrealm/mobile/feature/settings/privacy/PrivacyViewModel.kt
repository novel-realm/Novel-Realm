package com.novelrealm.mobile.feature.settings.privacy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.SocialPreferencesRequest
import com.novelrealm.client.model.SocialPreferencesResponse
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.account.UserRepository
import com.novelrealm.mobile.core.data.communitypick.SharedShelves
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A shelf of the phone the member may share, by the id the server gave it, with its count of novels. */
internal data class ShareableShelf(val id: Long, val name: String, val count: Long)

internal data class PrivacyUiState(
    val preferences: SocialPreferencesResponse? = null,
    val memberId: Long? = null,
    val shelves: List<ShareableShelf>? = null,
    val busy: Boolean = false,
    val error: ApiResult.Error? = null,
    val answered: Boolean = false,
) {

    /** The page is drawn from the first answer on, even a failure: the members blocked and muted open on their own. */
    val isShown: Boolean get() = preferences != null || answered
}

internal sealed interface PrivacyAction {
    data class Load(val shelves: Boolean = false, val preview: Boolean = false) : PrivacyAction
    data class Change(val patch: SocialPreferencesRequest) : PrivacyAction
}

/**
 * The privacy of the member's account, and the shelves of the phone it may share, by the ids the server gave them
 * (decision D13).
 */
internal class PrivacyViewModel(
    private val members: MemberRepository,
    private val users: UserRepository,
    private val sharedShelves: SharedShelves,
) : ViewModel() {
    private val state = MutableStateFlow(PrivacyUiState())
    val uiState: StateFlow<PrivacyUiState> = state.asStateFlow()

    private val pending = ArrayDeque<SocialPreferencesRequest>()
    private var confirmed: SocialPreferencesResponse? = null

    fun onAction(action: PrivacyAction) {
        if (action is PrivacyAction.Change) {
            pending.addLast(action.patch)
            publish(null)
        }

        if (state.value.busy) return

        state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            if (action is PrivacyAction.Load) load(action)

            while (pending.isNotEmpty()) {
                val result = members.updatePreferences(pending.first())
                pending.removeFirst()

                if (result is ApiResult.Success) confirmed = result.data

                publish(result as? ApiResult.Error ?: state.value.error)
            }

            state.update { it.copy(busy = false, answered = true) }
        }
    }

    private fun publish(error: ApiResult.Error?) {
        val visible = confirmed?.let { pending.fold(it) { prefs, patch -> prefs.preview(patch) } }

        state.update { it.copy(preferences = visible, error = error) }
    }

    private suspend fun load(action: PrivacyAction.Load) {
        when (val prefs = members.preferences()) {
            is ApiResult.Error -> state.update { it.copy(error = prefs) }
            is ApiResult.Success -> {
                confirmed = prefs.data
                publish(null)

                if (action.shelves) loadShelves() else if (action.preview) loadMember()
            }
        }
    }

    private suspend fun loadShelves() {
        val shelves = sharedShelves.await().mapNotNull { shelf ->
            shelf.serverCategoryId?.let { ShareableShelf(it, shelf.name, shelf.novels) }
        }

        state.update { it.copy(shelves = shelves) }
    }

    private suspend fun loadMember() {
        if (state.value.memberId != null) return

        when (val member = users.getMe()) {
            is ApiResult.Error -> state.update { it.copy(error = member) }
            is ApiResult.Success -> state.update { it.copy(memberId = member.data.id) }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = appContainer()
                PrivacyViewModel(app.memberRepository, app.userRepository, app.communityBooks.shelves)
            }
        }
    }
}

private fun SocialPreferencesResponse.preview(patch: SocialPreferencesRequest) = copy(
    privateProfile = patch.privateProfile ?: privateProfile,
    showComments = patch.showComments ?: showComments,
    showStats = patch.showStats ?: showStats,
    shareLibrary = patch.shareLibrary ?: shareLibrary,
    sharedShelfIds = patch.sharedShelfIds ?: sharedShelfIds,
)
