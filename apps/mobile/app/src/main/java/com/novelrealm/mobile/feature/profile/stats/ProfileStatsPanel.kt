package com.novelrealm.mobile.feature.profile.stats

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.ui.lifecycle.ReloadEffect
import com.novelrealm.mobile.feature.profile.content.ProfileTabKey
import com.novelrealm.mobile.feature.profile.content.TabSignals
import com.novelrealm.mobile.feature.profile.pager.ProfileTabArgs
import com.novelrealm.mobile.feature.profile.pager.ProfileTabReading
import com.novelrealm.mobile.feature.profile.pager.ProfileTabRefresh

/** The "Stats" tab of a profile. */
@Composable
fun ProfileStatsPanel(args: ProfileTabArgs, modifier: Modifier = Modifier,
    viewModel: ProfileStatsViewModel = viewModel(key = ProfileTabKey.viewModelKey("stats", args.member),
        factory = ProfileStatsViewModel.factory(ProfileTabKey.of(args.member)))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    val onAction: (ProfileStatsAction) -> Unit = { action ->
        when (action) {
            is ProfileStatsAction.OpenNovel -> args.navigation.onNovel(action.novel)
            else -> viewModel.onAction(action)
        }
    }

    ReloadEffect { viewModel.onAction(ProfileStatsAction.Shown) }
    TabSignals(args, { list.animateScrollToItem(0) }, { why ->
        if (why == ProfileTabRefresh.Pulled) viewModel.onAction(ProfileStatsAction.Refresh)
    }, ProfileTabReading(state.refreshing, state.error.takeIf { state.stats != null }))

    Box(modifier) { ProfileStatsTab(state, onAction, args.edges, list) }
}
