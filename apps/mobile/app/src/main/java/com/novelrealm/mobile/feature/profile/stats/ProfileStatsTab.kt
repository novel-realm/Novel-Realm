package com.novelrealm.mobile.feature.profile.stats

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import androidx.compose.ui.Modifier
import com.novelrealm.client.model.MemberStatsResponse
import com.novelrealm.client.model.StatsPeriod
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.chip.NrFilterPills
import com.novelrealm.mobile.core.designsystem.choice.NrChoice
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceGroup
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeleton
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonPattern
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.feature.profile.content.TabPlaceholder
import com.novelrealm.mobile.feature.profile.content.onlyYouNotice
import com.novelrealm.mobile.feature.profile.pager.ProfileTabEdges

/**
 * The reading stats of a profile: the figures of the period, then its charts. [list] is hoisted so that the panel can
 * bring it back to the top.
 */
@Composable
internal fun ProfileStatsTab(state: ProfileStatsUiState, onAction: (ProfileStatsAction) -> Unit,
    edges: ProfileTabEdges, list: LazyListState = rememberLazyListState()) {
    val stats = state.stats
    val periods = listOf(NrChoice(StatsPeriod.YEAR, stringResource(R.string.profile_stats_this_year)),
        NrChoice(StatsPeriod.ALL, stringResource(R.string.profile_stats_since_start)))

    LazyColumn(Modifier.fillMaxSize(), list,
        PaddingValues(top = NrSpace.sm, bottom = NrSpace.hero + edges.padding.calculateBottomPadding())) {
        onlyYouNotice(edges)
        item(key = "period") {
            NrFilterPills(NrChoiceGroup(periods, state.period), { onAction(ProfileStatsAction.SelectPeriod(it)) },
                Modifier.padding(horizontal = NrSpace.lg))
        }

        when {
            stats != null && state.empty -> item(key = "empty") {
                TabPlaceholder(Icons.Outlined.BarChart, stringResource(R.string.profile_stats_empty_period))
            }

            stats != null -> sections(stats) { onAction(ProfileStatsAction.OpenNovel(it)) }
            state.error != null -> item(key = "error") {
                TabPlaceholder(Icons.Outlined.BarChart, state.error.toUiText().resolve())
                NrButton(NrButtonSpec(stringResource(R.string.common_retry), NrButtonKind.Text),
                    { onAction(ProfileStatsAction.Refresh) })
            }
            else -> item(key = "loading") { NrSkeleton(NrSkeletonPattern.Text) }
        }
    }
}

private fun LazyListScope.sections(stats: MemberStatsResponse, onNovel: (CommunityNovel) -> Unit) {
    item(key = "overview") {
        StatsSection(stringResource(R.string.profile_stats_overview_title)) { StatsOverview(stats) }
    }

    item(key = "months") { StatsMonths(stats) }
    item(key = "calendar") { StatsCalendar(stats) }
    item(key = "novels") { StatsNovels(stats, onNovel) }
    item(key = "moment") { StatsMoment(stats) }
}
