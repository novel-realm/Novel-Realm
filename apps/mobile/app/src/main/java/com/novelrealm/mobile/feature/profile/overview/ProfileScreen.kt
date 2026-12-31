package com.novelrealm.mobile.feature.profile.overview

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.onConsumedWindowInsetsChanged
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.frame.NrBarMode
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrPhase
import com.novelrealm.mobile.core.designsystem.frame.NrRefresh
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.pager.NrCollapsingState
import com.novelrealm.mobile.core.designsystem.pager.rememberNrCollapsingState
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.lifecycle.PollEffect
import com.novelrealm.mobile.core.ui.lifecycle.ReadAgainEffect
import com.novelrealm.mobile.core.ui.lifecycle.ReloadEffect
import com.novelrealm.mobile.core.ui.noticequeue.memberNotice
import com.novelrealm.mobile.core.ui.noticequeue.memberNotices
import com.novelrealm.mobile.core.ui.opening.Opening
import com.novelrealm.mobile.core.ui.opening.ReportOpened
import com.novelrealm.mobile.core.ui.profilecard.ProfileTheme
import com.novelrealm.mobile.core.ui.profilecard.profileBannerHeight
import com.novelrealm.mobile.feature.profile.header.ProfileTopActions
import com.novelrealm.mobile.feature.profile.pager.ProfileBody
import com.novelrealm.mobile.feature.profile.pager.ProfileBodySpec
import com.novelrealm.mobile.feature.profile.pager.ProfileRefreshes


@Composable
fun ProfileScreen(
    navigation: ProfileNavigation,
    modifier: Modifier = Modifier,
    viewModel: ProfileViewModel = viewModel(factory = ProfileViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ReloadEffect { viewModel.onAction(ProfileAction.Refresh) }

    if (state.profile != null && !state.preview) PollEffect { viewModel.onAction(ProfileAction.Poll) }

    ReportOpened(Opening.Profile, ready = state.profile != null)
    ProfileContent(state, navigation, viewModel::onAction, modifier)
}

/**
 * The screen's chrome: the collapsing header's state and the status bar the banner grows under, none when a screen
 * around this one already keeps the page below it.
 */
internal data class ProfileChrome(val collapsing: NrCollapsingState, val statusBar: Dp)

@Composable
internal fun ProfileContent(
    state: ProfileUiState,
    navigation: ProfileNavigation,
    onAction: (ProfileAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var consumed by remember { mutableStateOf(WindowInsets(0)) }
    val statusBar = WindowInsets.statusBars.exclude(consumed).asPaddingValues().calculateTopPadding()
    val collapsing = rememberNrCollapsingState(state.profile?.member?.id, state.profile?.tabs?.isEmpty())
    val chrome = ProfileChrome(collapsing, statusBar)
    val bar = NrTopBarSpec(state.profile?.member?.pseudo ?: stringResource(R.string.profile_title), navigation.onBack,
        heroMode(state, chrome)) { ProfileTopActions(state, navigation, onAction) }

    val frame = if (navigation.onBack == null) NrFrame.Tab(bar) else NrFrame.Detail(bar)
    val queue = state.profileNotices(onAction)
    val refreshes = remember { ProfileRefreshes() }
    val pull = {
        onAction(ProfileAction.Pull)
        refreshes.request()
    }

    val feedback = profileFeedback(state, refreshes, pull)
    ReadAgainEffect(navigation.readAgain, state.busy, pull)

    val watched = modifier.onConsumedWindowInsetsChanged { consumed = it }

    ProfileTheme(state.profile?.accent, state.profile?.bannerUrl) { tinted ->
        NrScreen(frame, feedback.copy(notices = queue), watched) { padding ->
            if (state.profile != null) {
                ProfileBody(ProfileBodySpec(state, navigation, onAction, refreshes, tinted), chrome, padding)
            }
        }
    }
}

private const val FOLLOW_NOTICE_MS = 5_000L

private fun ProfileUiState.profileNotices(send: (ProfileAction) -> Unit) = memberNotices(buildList {
    if (alertPrompt == AlertPrompt.Notice && alerts != null && profile != null) {
        val message = UiText.Resource(R.string.profile_alerts_notice, listOf(profile.member.pseudo))

        add(NrNotice("follow", message, UiText.Resource(R.string.profile_alerts_adjust),
            endsWithScreen = true, timeoutMillis = FOLLOW_NOTICE_MS))
    }

    addAll(notices.map(::memberNotice))
}) { id, performed ->
    if (id == "follow") send(ProfileAction.ChooseAlerts(performed))
    else send(ProfileAction.NoticeHandled(id))
}

@Composable
private fun heroMode(state: ProfileUiState, chrome: ProfileChrome): NrBarMode {
    if (state.profile == null || state.unavailable) return NrBarMode.Fixed

    val density = LocalDensity.current
    val banner = profileBannerHeight(chrome.statusBar)
    val overCover by remember(chrome.collapsing, banner) {
        derivedStateOf {
            val visible = banner + with(density) { chrome.collapsing.offset.toDp() }
            visible > chrome.statusBar + NrSize.bar
        }
    }

    return if (overCover) NrBarMode.OverCover else NrBarMode.PastCover
}

/**
 * The pull indicator turns until the profile and the first page of its current tab have both arrived, and the banner
 * says why either could not.
 */
@Composable
private fun profileFeedback(state: ProfileUiState, tab: ProfileRefreshes, refresh: () -> Unit): NrScreenFeedback {
    if (state.unavailable) {
        return NrScreenFeedback(NrPhase.Empty(NrMessage(stringResource(R.string.profile_unavailable), "")))
    }

    val base = accountFeedback(state.error ?: tab.tabError, state.profile != null, refresh)
    val preview = NrMessage(stringResource(R.string.profile_preview_notice), "")
        .takeIf { state.preview && state.profile != null }

    return base.copy(banner = base.banner ?: preview,
        refresh = NrRefresh(state.refreshing || tab.tabRefreshing, refresh).takeIf { state.profile != null })
}

/** A hero page draws under its bar: the header then stops under the status bar and the bar, not at the top. */
internal fun pinnedTop(padding: PaddingValues, statusBar: Dp): Dp =
    if (padding.calculateTopPadding() == NrSpace.none) statusBar + NrSize.bar else NrSpace.none

internal fun Modifier.profilePadding(padding: PaddingValues): Modifier =
    fillMaxSize().padding(top = padding.calculateTopPadding())
