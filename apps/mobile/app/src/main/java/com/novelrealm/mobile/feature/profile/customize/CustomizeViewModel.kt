package com.novelrealm.mobile.feature.profile.customize

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.SocialPreferencesResponse
import com.novelrealm.client.model.SocialPreferencesRequest
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.account.UserRepository
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val PROFILE_OPTIONS = "profile-options"

/**
 * The choices wait in a draft until the owner saves, with the pseudo and the bio of the same screen; leaving without
 * saving drops them.
 */
class CustomizeViewModel(private val members: MemberRepository, private val users: UserRepository,
    private val drafts: DraftFolder? = null) : ViewModel() {
    private val state = MutableStateFlow(CustomizeUiState())
    private var reading: Job? = null
    val uiState: StateFlow<CustomizeUiState> = state.asStateFlow()

    fun onAction(action: CustomizeAction) {
        when (action) {
            CustomizeAction.Load -> load()
            CustomizeAction.Save -> save()
            else -> {
                state.update { current ->
                    if (current.saving) current else current.copy(draft = current.draft?.apply(action), saved = false)
                }

                drafts?.save(PROFILE_OPTIONS, SocialPreferencesRequest.serializer(), state.value.changes)
            }
        }
    }

    internal fun discard() {
        if (state.value.dirty) drafts?.clear(PROFILE_OPTIONS)
    }

    private fun load() {
        if (state.value.saving) return

        reading?.cancel()
        reading = viewModelScope.launch {
            val preferences = members.preferences()
            val account = users.getMe()
            val owner = (account as? ApiResult.Success)?.data?.id
            val profile = owner?.let { members.profile(it) }
            val failure = listOfNotNull(preferences, account, profile).filterIsInstance<ApiResult.Error>().firstOrNull()

            // The first draft must include the owner's local changes, even when only the account read failed.
            val fresh = (preferences as? ApiResult.Success)?.data?.takeIf { owner != null }
            val pinned = fresh?.pinnedPostId?.let { members.post(it) }
            val stored = if (fresh == null) null else drafts?.takeIf { it.owner == owner }
                ?.load(PROFILE_OPTIONS, SocialPreferencesRequest.serializer()) {
                    it.applyTo(CustomizeDraft.of(fresh)).patch(fresh)
                }

            state.update {
                it.loaded(fresh, stored).copy(profile = (profile as? ApiResult.Success)?.data ?: it.profile,
                    pinned = if (fresh == null) it.pinned else (pinned as? ApiResult.Success)?.data,
                    error = failure?.toUiText(), loadFailed = failure != null)
            }
        }
    }

    private fun save() {
        val current = state.value

        if (current.saving) return

        val changes = current.changes ?: return state.update { it.copy(saved = true) }

        reading?.cancel()
        state.update { it.copy(saving = true, saved = false, error = null, loadFailed = false) }
        viewModelScope.launch {
            when (val result = members.updatePreferences(changes)) {
                is ApiResult.Success -> {
                    discard()
                    state.update {
                        it.copy(preferences = result.data, draft = CustomizeDraft.of(result.data), saving = false,
                            saved = true)
                    }
                }
                is ApiResult.Error -> state.update { it.copy(saving = false, error = result.toUiText()) }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                CustomizeViewModel(container.memberRepository, container.userRepository,
                    container.composer.localDrafts.open())
            }
        }
    }
}

/** Fresh preferences from the server, under the draft the owner is still working on. */
private fun CustomizeUiState.loaded(fresh: SocialPreferencesResponse?,
    kept: SocialPreferencesRequest?): CustomizeUiState {
    fresh ?: return this

    val base = preferences?.let(CustomizeDraft::of)
    val next = CustomizeDraft.of(fresh)
    val pending = when {
        base != null && draft != null -> draft.rebase(base, next)
        kept != null -> kept.applyTo(next)
        else -> next
    }

    return copy(preferences = fresh, draft = pending)
}

private fun SocialPreferencesRequest.applyTo(base: CustomizeDraft) = CustomizeDraft(
    (accent ?: base.accent)?.ifEmpty { null },
    showComments ?: base.showComments, showStats ?: base.showStats, (shareLibrary ?: base.shareLibrary) &&
        (sharedShelfIds?.isNotEmpty() ?: base.sharedIds.isNotEmpty()), sharedShelfIds?.toSet() ?: base.sharedIds,
)
