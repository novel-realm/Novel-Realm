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
    val savedShelves: Boolean = false,
    val error: ApiResult.Error? = null,
    val answered: Boolean = false,
) {

    /** The page is drawn from the first answer on, even a failure: the members blocked and muted open on their own. */
    val isShown: Boolean get() = preferences != null || answered
}

internal sealed interface PrivacyAction {
    data class Load(val shelves: Boolean = false) : PrivacyAction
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

    fun onAction(action: PrivacyAction) {
        if (state.value.busy) return
        state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (action) {
                is PrivacyAction.Load -> load(action.shelves)
                is PrivacyAction.Change -> change(action.patch)
            }

            state.update { it.copy(busy = false, answered = true) }
        }
    }

    private suspend fun load(withShelves: Boolean) {
        when (val prefs = members.preferences()) {
            is ApiResult.Error -> state.update { it.copy(error = prefs) }
            is ApiResult.Success -> {
                state.update { it.copy(preferences = prefs.data) }

                if (withShelves) loadShelves() else loadMember()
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

    private suspend fun change(patch: SocialPreferencesRequest) {
        when (val result = members.updatePreferences(patch)) {
            is ApiResult.Error -> state.update { it.copy(error = result) }
            is ApiResult.Success -> state.update {
                it.copy(preferences = result.data, savedShelves = patch.sharedShelfIds != null)
            }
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
