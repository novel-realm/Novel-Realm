package com.novelrealm.mobile.feature.profile.overview

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.FollowAlerts
import com.novelrealm.client.model.MemberProfileResponse
import com.novelrealm.client.model.UserResponse
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.account.Restriction
import com.novelrealm.mobile.core.data.profile.MemberAlertsRepository
import com.novelrealm.mobile.core.data.profile.ProfileSources
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGesture
import com.novelrealm.mobile.core.ui.noticequeue.ImmediateGestures
import com.novelrealm.mobile.core.ui.noticequeue.MemberFeedback
import com.novelrealm.mobile.core.ui.block.BlockPrompt
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_GONE
import java.net.HttpURLConnection.HTTP_NOT_FOUND

class ProfileViewModel(
    handle: SavedStateHandle,
    private val sources: ProfileSources,
    private val relationships: RelationshipRepository,
    private val alerts: MemberAlertsRepository,
) : ViewModel() {
    private val requestedId = handle.get<Long>("userId")
    private val preview = handle.get<Boolean>("preview") == true
    private val state = MutableStateFlow(initialState(handle.get<Boolean>("fromConversation") == true))
    val uiState: StateFlow<ProfileUiState> = state.asStateFlow()
    private val gestures = ImmediateGestures<Long>(viewModelScope)
    private val writing get() = state.value.busy || state.value.savingAlerts
    private var read: Job? = null

    init {
        if (requestedId != null && !preview) observeSafety(requestedId)
    }

    private fun observeSafety(memberId: Long) {
        viewModelScope.launch {
            relationships.reportedMembers.collect { id ->
                if (id == memberId) state.update { it.reported() }
            }
        }

        viewModelScope.launch {
            relationships.restrictionChanges.filter { it.memberId == memberId }.collect { change ->
                if (change.blocks) afterBlock()
                else if (change.restriction == Restriction.Mute) state.update { it.muted(change.active) }
            }
        }
    }

    private fun afterBlock() {
        state.update { it.copy(profile = null, reach = null, loading = true, error = null) }

        if (!writing) refresh()
    }

    fun onAction(action: ProfileAction) {
        when (action) {
            ProfileAction.Refresh -> if (!writing) refresh()
            ProfileAction.Poll -> poll()
            ProfileAction.Pull -> if (!writing) {
                state.update { it.copy(refreshing = true) }
                refresh()
            }
            is ProfileAction.ChooseAlerts -> state.update {
                val open = action.open && it.alerts != null

                it.copy(alertPrompt = if (open) AlertPrompt.Sheet else AlertPrompt.None)
            }
            is ProfileAction.Alerts -> setAlerts(action.level)
            is ProfileAction.Change -> state.value.profile?.member?.id?.let { change(it, action.command) }
            is ProfileAction.AskBlock -> state.update { current ->
                val member = current.profile?.member?.takeIf { action.open }
                current.copy(blocking = member?.let { BlockPrompt(it.id, it.pseudo) })
            }
            is ProfileAction.SuggestionError -> state.update { it.copy(notices = it.notices + action.feedback) }
            is ProfileAction.NoticeHandled -> state.update { current ->
                current.copy(notices = current.notices.filterNot { it.id == action.id })
            }
            ProfileAction.CloseSimilar -> state.update { it.copy(similar = false) }
        }
    }

    private fun poll() {
        if (writing || read?.isActive == true || state.value.profile == null) return

        refresh(poll = true)
    }

    private fun refresh(poll: Boolean = false) {
        read?.cancel()
        state.update { it.copy(loading = true, error = null) }
        read = viewModelScope.launch {
            val member = if (poll) state.value.profile?.member?.id else requestedId
            val visiting = requestedId?.takeUnless { preview }
            val candidate = visiting?.let { id -> sources.directory?.let { async { it.candidate(id) } } }
            val result = member?.let { sources.members.profile(it, preview) } ?: ownProfile()
            finishRead(result)

            if (!poll && result is ApiResult.Success && visiting != null) {
                viewModelScope.launch { sources.notifications?.readTarget("MEMBER", visiting) }
            }

            if (state.value.unavailable && visiting != null) {
                candidate?.cancel()
                relationships.profileUnavailable(visiting)

                return@launch
            }

            (candidate?.await() as? ApiResult.Success)?.let { found -> state.update { it.copy(reach = found.data) } }
        }
    }

    /** The own profile this process last read shows at once, before the first refresh, as Mihon draws its library. */
    private fun initialState(fromConversation: Boolean): ProfileUiState {
        val remembered = sources.members.lastOwnProfile().takeIf { requestedId == null && !preview }

        return ProfileUiState(profile = remembered, loading = remembered == null, preview = preview,
            fromConversation = fromConversation)
    }

    /**
     * The id kept at sign-in lets the profile leave with the account rather than after it; a session that predates it
     * reads the account first.
     */
    private suspend fun ownProfile(): ApiResult<MemberProfileResponse> {
        val known = sources.members.ownId()
            ?: return when (val account = account()) {
                is ApiResult.Error -> account
                is ApiResult.Success -> sources.members.profile(account.data.id, preview)
            }

        viewModelScope.launch { account() }

        return sources.members.profile(known, preview)
    }

    private suspend fun account(): ApiResult<UserResponse> = sources.users.getMe()

    private fun finishRead(result: ApiResult<MemberProfileResponse>) {
        state.update { current ->
            when (result) {
                is ApiResult.Success -> current.copy(profile = result.data, loading = false, refreshing = false,
                    unavailable = false, error = null)
                is ApiResult.Error -> {
                    val unavailable = result.code in unavailableCodes
                    current.copy(profile = current.profile.takeUnless { unavailable }, loading = false,
                        reach = current.reach.takeUnless { unavailable }, refreshing = false,
                        unavailable = unavailable, error = result)
                }
            }
        }
    }

    private fun setAlerts(level: FollowAlerts) {
        val id = requestedId
        val before = state.value.alerts

        if (id == null || before == null) return

        if (writing || before == level || level == FollowAlerts.UNKNOWN_DEFAULT_OPEN_API) return

        val reload = state.value.loading

        if (reload) read?.cancel()

        gestures.run(id, ImmediateGesture(
            show = { state.update { it.withAlerts(level, saving = true) } },
            send = { alerts.update(id, level) },
            undo = { error ->
                state.update {
                    it.withAlerts(before, saving = false).copy(notices = it.notices + MemberFeedback(error))
                }

                if (reload || state.value.profile == null || error.code in unavailableCodes) refresh()
            },
        )) { result ->
            state.update { it.withAlerts(result.alerts ?: level, saving = false) }

            if (reload || state.value.profile == null) refresh()
        }
    }

    private fun change(id: Long, command: MemberCommand) {
        if (preview || writing) return

        read?.cancel()
        state.update { it.copy(busy = true, loading = false, blocking = it.blocking?.copy(busy = true, error = null)) }
        viewModelScope.launch {
            when (val result = relationships.change(id, command)) {
                is ApiResult.Error -> {
                    state.update { it.afterRefusal(command, result) }
                    refresh()
                }
                is ApiResult.Success -> {
                    state.update { it.afterCommand(command, result.data) }
                    refresh()
                }
            }
        }
    }

    companion object {
        private val unavailableCodes = setOf(HTTP_FORBIDDEN, HTTP_NOT_FOUND, HTTP_GONE)

        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                val sources = ProfileSources(container.memberRepository, container.userRepository,
                    container.messageDirectoryRepository, container.notificationRepository)

                ProfileViewModel(createSavedStateHandle(), sources, container.relationshipRepository,
                    container.memberAlertsRepository)
            }
        }
    }
}
