package com.novelrealm.mobile.feature.profile.stats

import com.novelrealm.client.model.MemberStatsResponse
import com.novelrealm.client.model.StatsPeriod
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.network.ApiResult

/**
 * The stats of each period once loaded, so that switching back shows them at once while they are read again.
 * [refreshing] is true while a pull reads those on screen again.
 */
data class ProfileStatsUiState(
    val owner: Boolean = false,
    val period: StatsPeriod = StatsPeriod.YEAR,
    val loaded: Map<StatsPeriod, MemberStatsResponse> = emptyMap(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: ApiResult.Error? = null,
) {
    val stats: MemberStatsResponse? get() = loaded[period]

    /** Nothing to show: no reading in the period, nor in the streaks and the calendar, which span the years. */
    val empty: Boolean get() = stats?.run {
        chaptersRead == 0L && readingTimeMs == 0L && (longestStreak ?: 0L) == 0L &&
            days.orEmpty().all { it.chapters == 0L }
    } == true
}

sealed interface ProfileStatsAction {
    data class SelectPeriod(val period: StatsPeriod) : ProfileStatsAction
    data object Refresh : ProfileStatsAction

    /** The tab comes on screen, back from a reading maybe: its figures are read, without a word when some show. */
    data object Shown : ProfileStatsAction
    data class OpenNovel(val novel: CommunityNovel) : ProfileStatsAction
}
