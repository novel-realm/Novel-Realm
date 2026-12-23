package com.novelrealm.mobile.feature.profile.stats

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.client.model.StatsPeriod
import com.novelrealm.mobile.core.data.profile.ProfileContentRepository
import com.novelrealm.mobile.core.data.profile.StatsQuery
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.profile.content.ProfileTabKey
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId

/** The reading stats of a member over this year or their whole history, counted in the reader's time zone. */
class ProfileStatsViewModel(handle: SavedStateHandle, private val content: ProfileContentRepository) : ViewModel() {
    private val member = ProfileTabKey.from(handle)
    private val state = MutableStateFlow(ProfileStatsUiState(owner = member.owner))
    private var request: Job? = null

    val uiState: StateFlow<ProfileStatsUiState> = state.asStateFlow()

    fun onAction(action: ProfileStatsAction) {
        when (action) {
            is ProfileStatsAction.SelectPeriod -> select(action.period)
            ProfileStatsAction.Refresh -> load(state.value.period, pulled = true)
            ProfileStatsAction.Shown -> load(state.value.period)
            is ProfileStatsAction.OpenNovel -> Unit
        }
    }

    private fun select(period: StatsPeriod) {
        state.update { it.copy(period = period) }
        load(period)
    }

    private fun load(period: StatsPeriod, pulled: Boolean = false) {
        request?.cancel()
        state.update { it.copy(loading = true, refreshing = pulled, error = null) }
        request = viewModelScope.launch {
            val result = content.stats(member.memberId, StatsQuery(period, ZoneId.systemDefault().id, member.preview))

            state.update {
                when (result) {
                    is ApiResult.Success -> it.copy(loaded = it.loaded + (period to result.data), loading = false,
                        refreshing = false)
                    is ApiResult.Error -> it.copy(error = result, loading = false, refreshing = false)
                }
            }
        }
    }

    companion object {
        internal fun factory(member: ProfileTabKey) = viewModelFactory {
            initializer {
                ProfileStatsViewModel(member.savedIn(createSavedStateHandle()), appContainer().profileContentRepository)
            }
        }
    }
}
