package com.novelrealm.mobile.feature.profile.pager

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.client.model.MemberAudience
import com.novelrealm.client.model.MemberProfileResponse
import com.novelrealm.mobile.core.designsystem.pager.NrCollapsingPager
import com.novelrealm.mobile.core.designsystem.pager.NrCollapsingSlots
import com.novelrealm.mobile.core.designsystem.pager.NrPagerTabRow
import com.novelrealm.mobile.core.designsystem.pager.NrPagerTabs
import com.novelrealm.mobile.core.designsystem.tabs.CountedTab
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.lifecycle.ReloadEffect
import com.novelrealm.mobile.feature.profile.header.PrivateProfileNotice
import com.novelrealm.mobile.feature.profile.header.ProfileHeader
import com.novelrealm.mobile.feature.profile.header.ProfileHeaderActions
import com.novelrealm.mobile.feature.profile.header.ProfileHeaderMotion
import com.novelrealm.mobile.feature.profile.overview.ProfileAction
import com.novelrealm.mobile.feature.profile.overview.ProfileChrome
import com.novelrealm.mobile.feature.profile.overview.ProfileNavigation
import com.novelrealm.mobile.feature.profile.overview.ProfileUiState
import com.novelrealm.mobile.feature.profile.overview.memberSinceLabel
import com.novelrealm.mobile.feature.profile.overview.pinnedTop
import com.novelrealm.mobile.feature.profile.overview.profilePadding
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * Requests addressed to one page of the pager, by its index: a reload, or a scroll back to its first item.
 * [tabRefreshing] holds while a page reloads its first page, so that one indicator covers the profile and its tab, and
 * [tabError] says why the page [shown] could not read its rows again.
 */
internal class ProfileRefreshes {
    private val reloads = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val tops = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    private val returned = MutableStateFlow(emptySet<Int>())
    private val readings = mutableStateMapOf<Int, ProfileTabReading>()
    var shown by mutableIntStateOf(0)

    val tabRefreshing: Boolean get() = readings.values.any { it.refreshing }
    val tabError: ApiResult.Error? get() = readings[shown]?.error

    fun request() {
        reloads.tryEmit(Unit)
    }

    /** The member came back to the profile: each of its [pages] reads its content again once it shows. */
    fun comeBack(pages: Int) {
        returned.value = (0 until pages).toSet()
    }

    fun report(page: Int, reading: ProfileTabReading) {
        readings[page] = reading
    }

    fun top(page: Int) {
        tops.tryEmit(page)
    }

    fun reloadsOf(page: Int, pager: PagerState): Flow<ProfileTabRefresh> = merge(
        reloads.filter { pager.currentPage == page }.map { ProfileTabRefresh.Pulled },
        combine(returned, snapshotFlow { pager.currentPage }) { stale, current -> current == page && page in stale }
            .filter { it }
            .onEach { returned.update { stale -> stale - page } }
            .map { ProfileTabRefresh.Returned },
    )

    fun topsOf(page: Int): Flow<Unit> = tops.filter { it == page }.map { }
}

internal data class ProfileBodySpec(
    val state: ProfileUiState,
    val navigation: ProfileNavigation,
    val onAction: (ProfileAction) -> Unit,
    val refreshes: ProfileRefreshes,
    val tinted: Boolean = false,
)

@Composable
internal fun ProfileBody(spec: ProfileBodySpec, chrome: ProfileChrome, padding: PaddingValues) {
    val profile = spec.state.profile ?: return
    val locale = LocalConfiguration.current.locales[0]
    val pages = remember(profile.tabs, profile.ownerOnlyTabs) { profile.pages() }
    val pager = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val collapsing = chrome.collapsing
    val showActivity = {
        val activity = pages.indexOfFirst { it.tab == ProfileTab.Activity }

        if (activity >= 0) scope.launch { pager.animateScrollToPage(activity) }
    }

    val pinned = pinnedTop(padding, chrome.statusBar)
    val underStatusBar = if (pinned > NrSpace.none) chrome.statusBar else NrSpace.none
    val header: @Composable () -> Unit = {
        ProfileHeader(spec.state, ProfileHeaderActions(spec.navigation, { showActivity() }, spec.onAction),
            ProfileHeaderMotion(underStatusBar) { -collapsing.offset }, spec.tinted)
    }

    LaunchedEffect(spec.navigation.scrollToTop, pager) {
        spec.navigation.scrollToTop.collect {
            spec.refreshes.top(pager.currentPage)
            collapsing.expand()
        }
    }

    if (pages.isEmpty()) {
        ClosedProfile(profile, header, { spec.onAction(ProfileAction.Change(MemberCommand.Unblock)) },
            Modifier.profilePadding(padding))

        return
    }

    val tabs = pages.map { CountedTab(stringResource(it.tab.title)) }
    val staging = rememberPagerStaging()

    SideEffect(pager.currentPage) { spec.refreshes.shown = pager.currentPage }
    ReloadEffect(returnsOnly = true) { spec.refreshes.comeBack(pages.size) }

    NrCollapsingPager(collapsing, NrCollapsingSlots(header, {
        NrPagerTabRow(NrPagerTabs(tabs, pager, Color.Unspecified, collapsing.collapsed) { spec.refreshes.top(it) })
    }, { bottom ->
        if (staging.pages) {
            ProfilePager(PagerSlot(spec, pages, pager, locale), staging.ahead, bottom)
        }
        else Box(Modifier.fillMaxSize())
    }, pinned), padding.calculateBottomPadding(), Modifier.profilePadding(padding))
}

/** What the pager of a profile shows: the profile and its pages. */
private data class PagerSlot(val spec: ProfileBodySpec, val pages: List<ProfileTabPage>, val pager: PagerState,
    val locale: java.util.Locale)

@Composable
private fun ProfilePager(slot: PagerSlot, ahead: Int, bottom: PaddingValues) {
    val spec = slot.spec
    val profile = spec.state.profile ?: return
    val pages = slot.pages
    val pager = slot.pager

    HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = ahead,
        key = { pages[it].tab.kind }, verticalAlignment = Alignment.Top) { index ->

        val requests = remember(index, pager) {
            ProfilePageRequests(spec.refreshes.topsOf(index), spec.refreshes.reloadsOf(index, pager)) {
                spec.refreshes.report(index, it)
            }
        }

        val args = tabArgs(slot, profile, bottom, requests)
            .copy(onReading = requests.report, onlyYou = pages[index].onlyYou)
        ProfilePageContent(pages[index].tab, args, profile.sharedShelves, Modifier.fillMaxSize())
    }
}

/**
 * When the pager comes in: the header and the tab row take the frame the profile arrives in, the pages the next one,
 * so that the two do not make one frame of 60 ms; the page beside the shown one is composed ahead, for a swipe, once
 * the shown one has settled, rather than in that same frame with a second request to the server.
 */
private class PagerStaging {
    var pages by mutableStateOf(false)
    var ahead by mutableIntStateOf(0)
}

@Composable
private fun rememberPagerStaging(): PagerStaging {
    val staging = remember { PagerStaging() }

    LaunchedEffect(staging) {
        withFrameNanos { }
        staging.pages = true
        delay(NEIGHBOUR_DELAY_MILLIS)
        staging.ahead = 1
    }

    return staging
}

private const val NEIGHBOUR_DELAY_MILLIS = 1_000L

private data class ProfilePageRequests(val scrollToTop: Flow<Unit>, val reloads: Flow<ProfileTabRefresh>,
    val report: (ProfileTabReading) -> Unit)

@Composable
private fun ClosedProfile(profile: MemberProfileResponse, header: @Composable () -> Unit, onUnblock: () -> Unit,
    modifier: Modifier = Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        header()

        if (profile.audience == MemberAudience.LIMITED || profile.blocked) PrivateProfileNotice(profile, onUnblock)
    }
}

private fun tabArgs(slot: PagerSlot, profile: MemberProfileResponse, bottom: PaddingValues,
    requests: ProfilePageRequests): ProfileTabArgs {
    val spec = slot.spec
    val locale = slot.locale
    val state = spec.state
    val navigation = spec.navigation
    val member = ProfileTabMember(profile.member.id, profile.member.pseudo, state.owner && !state.preview,
        state.preview, profile.pinnedPostId, profile.accent,
        memberSinceLabel(profile.memberSince, ZoneId.systemDefault(), locale))

    val tabs = ProfileTabNavigation(navigation.onOpen, navigation.onNovel, navigation.onCustomize) {
        spec.onAction(ProfileAction.Refresh)
    }

    return ProfileTabArgs(member, tabs, bottom, requests.scrollToTop, requests.reloads)
}
