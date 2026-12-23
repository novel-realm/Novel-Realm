package com.novelrealm.mobile.feature.profile.stats

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.api.MemberStatsApi
import com.novelrealm.client.model.MemberStatsResponse
import com.novelrealm.client.model.StatsPeriod
import com.novelrealm.mobile.core.data.profile.ProfileContentRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.feature.profile.content.ProfileTabKey
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The figures follow the readings the member makes between two looks at the tab. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileStatsViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val server = StatsServer()

    @Test
    fun comingBackReadsTheFiguresAgainWithoutTheIndicator() {
        val viewModel = viewModel()

        server.chapters = 3
        server.gate = CompletableDeferred()
        viewModel.onAction(ProfileStatsAction.Shown)

        assertEquals(0L, viewModel.uiState.value.stats?.chaptersRead)
        assertFalse(viewModel.uiState.value.refreshing)

        server.gate?.complete(Unit)

        assertEquals(3L, viewModel.uiState.value.stats?.chaptersRead)
    }

    @Test
    fun aPeriodReadBeforeIsReadAgainWhenTheMemberComesBackToIt() {
        val viewModel = viewModel()

        viewModel.onAction(ProfileStatsAction.SelectPeriod(StatsPeriod.ALL))
        viewModel.onAction(ProfileStatsAction.SelectPeriod(StatsPeriod.YEAR))
        server.chapters = 3
        viewModel.onAction(ProfileStatsAction.Refresh)
        viewModel.onAction(ProfileStatsAction.SelectPeriod(StatsPeriod.ALL))

        assertEquals(3L, viewModel.uiState.value.stats?.chaptersRead)
    }

    @Test
    fun aPullTurnsTheIndicatorUntilItsAnswerAndAFailureKeepsTheFigures() {
        server.chapters = 3

        val viewModel = viewModel()

        server.gate = CompletableDeferred()
        viewModel.onAction(ProfileStatsAction.Refresh)

        assertTrue(viewModel.uiState.value.refreshing)

        server.gate?.completeExceptionally(IOException("offline"))

        assertFalse(viewModel.uiState.value.refreshing)
        assertEquals(3L, viewModel.uiState.value.stats?.chaptersRead)
    }

    /** The view model of a tab on screen, its first figures read. */
    private fun viewModel() = statsViewModel(server).apply { onAction(ProfileStatsAction.Shown) }
}

/** The view model of the owner's Stats tab over [server]; the other sources of a profile are never called. */
internal fun statsViewModel(server: StatsServer): ProfileStatsViewModel {
    val publications = SocialPublicationRepository(unusedApi(), unusedApi(), unusedApi(), unusedApi(), unusedApi())
    val content = ProfileContentRepository(unusedApi(), publications, unusedApi(), server, unusedApi())

    return ProfileStatsViewModel(ProfileTabKey(1, owner = true, preview = false, pseudo = "qa")
        .savedIn(SavedStateHandle()), content)
}

/** Answers [chapters] read in either period, once [gate] opens when there is one. */
internal class StatsServer : MemberStatsApi by unusedApi<MemberStatsApi>() {
    var chapters = 0L
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun stats(id: Long, period: StatsPeriod?, tz: String?, preview: Boolean?): MemberStatsResponse {
        gate?.await()

        return statsOf(chapters, period = checkNotNull(period))
    }
}
