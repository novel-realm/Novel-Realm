package com.novelrealm.mobile.app.root

import com.novelrealm.mobile.app.community.ReportPanel
import com.novelrealm.mobile.app.community.CommunityTermsPanel
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.net.toUri
import androidx.core.util.Consumer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.app.notify.permission.NotificationPermissionPanel
import com.novelrealm.mobile.app.statebanner.AppStatePanel
import com.novelrealm.mobile.app.update.AppUpdatePanel
import com.novelrealm.mobile.app.update.AppUpdateViewModel
import com.novelrealm.mobile.core.data.preferences.OwnBanner
import com.novelrealm.mobile.core.data.preferences.ThemeMode
import com.novelrealm.mobile.core.designsystem.colorscheme.system.PaletteOptions
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.motion.systemMotion
import com.novelrealm.mobile.core.designsystem.seedtheme.knowImageSeed
import com.novelrealm.mobile.core.designsystem.seedtheme.rememberImageSeed
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.surface.NrBarsLook
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceRole
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.surface.NrSystemBars
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.feature.auth.session.SessionNavigation
import com.novelrealm.mobile.feature.auth.stage.AuthScreen
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute
import com.novelrealm.mobile.feature.webview.check.SiteCheckScreen
import java.net.URI

/**
 * The entry point of the app: the root navigation once signed in, the sign-in screens otherwise, drawn with the theme
 * of the preferences, under the update prompt. The ViewModels of the root and of the sign-in screens live as long as
 * the activity, outside any navigation graph. The permission to notify is asked once signed in, and never while the
 * update prompt shows: the root reads the prompt from the same ViewModel as its panel, the activity's.
 */
@Composable
fun AppRootScreen(
    modifier: Modifier = Modifier,
    viewModel: AppRootViewModel = viewModel(factory = AppRootViewModel.Factory),
    updateViewModel: AppUpdateViewModel = viewModel(factory = AppUpdateViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val update by updateViewModel.uiState.collectAsStateWithLifecycle()
    val (appLink, consumeLink) = rememberAppLink(uiState.accountId)
    val darkTheme = when (uiState.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    AppSystemBars(darkTheme)

    val seed = rememberOwnSeed(uiState.ownBanner) { url, seed ->
        viewModel.onAction(AppRootAction.BannerSampled(url, seed))
    }

    val palette = PaletteOptions.fromId(uiState.themeChoice.theme.id, uiState.themeChoice.pureBlack)
    val appearance = NrAppearance(darkTheme, systemMotion(), palette.copy(seed = seed))

    NovelRealmTheme(appearance) {
        NrSurface(NrSurfaceSpec(NrSurfaceRole.Canvas, NrShape.none), modifier.fillMaxSize()) {
            SessionNavigation(uiState.isSignedIn, uiState.accountId, signedOut = {
                AppStatePanel(immersive = false) {
                    NrScreen(NrFrame.Detail()) { padding -> AuthScreen(Modifier.padding(padding)) }
                }
            }) { discardNavigation ->
                ReportPanel(uiState.accountId)
                AppNavHost(RootNavigation(
                    onLogout = discardNavigation,
                    appLink = appLink,
                    consumeLink = consumeLink,
                    pendingTarget = uiState.pendingTarget,
                    openNotice = { viewModel.onAction(AppRootAction.OpenNotification(it)) },
                    onOpenTarget = { target -> viewModel.onAction(AppRootAction.NotificationOpened(target)) },
                ), this@NovelRealmTheme)
            }

            val terms by viewModel.terms.collectAsStateWithLifecycle()
            terms?.let { CommunityTermsPanel(it, viewModel::acceptRules) }

            SiteCheckScreen()
            AppUpdatePanel()
            NotificationPermissionPanel(canAsk = uiState.isSignedIn && update.offer == null)
        }
    }
}

/**
 * The colour of the member's own banner: the one kept from the last launch, or the banner sampled once it changed,
 * which [onSample] keeps for the next launch.
 */
@Composable
private fun rememberOwnSeed(banner: OwnBanner?, onSample: (String, Int?) -> Unit): Int? {
    val url = banner?.url
    val known = banner?.seed
    val sampled = rememberImageSeed(resolveImageUrl(url).takeIf { known == null })
    val report by rememberUpdatedState(onSample)

    SideEffect(url, sampled) {
        if (url != null && sampled != null) report(url, sampled)
    }

    SideEffect(url, known) {
        val resolved = resolveImageUrl(url)

        if (resolved != null && known != null) knowImageSeed(resolved, known)
    }

    return banner?.seed ?: sampled
}

@Composable
internal fun AppSystemBars(dark: Boolean) = NrSystemBars(NrBarsLook(lightBackground = !dark))

/** Takes the bars back from a chapter, which keeps them until it has left, as soon as another screen comes in. */
@Composable
internal fun RouteStack.AppBarsEffect(dark: Boolean) {
    if (top !is ReaderRoute) AppSystemBars(dark)
}

internal fun socialDestination(value: String): Any? {
    val uri = runCatching { URI(value) }.getOrNull()
        ?.takeIf { it.scheme == "novelrealm" && it.rawUserInfo == null && it.port == -1 }
    val id = uri?.path?.removePrefix("/")?.toLongOrNull()?.takeIf { it > 0 } ?: return null

    return when (uri.host) {
        "posts" -> PostRoute(id)
        "members" -> PublicProfileRoute(id)
        else -> null
    }
}

/** The link of the repository a `novelrealm://add-repo?url=` link offers, Mihon's `tachiyomi://add-repo?url=`. */
internal fun offeredRepository(value: String): String? =
    value.toUri().takeIf { it.scheme == "novelrealm" && it.host == "add-repo" }?.getQueryParameter("url")
        ?.takeIf(String::isNotBlank)

/**
 * The link that opened the app, until the navigation follows it, and what forgets it then. A sign-in starts the task
 * again a moment later, which would close the page of the link: once [accountId] changes, the link waits on the intent
 * of the activity for the new task to follow it.
 */
@Composable
internal fun rememberAppLink(accountId: Long?): Pair<String?, () -> Unit> {
    val activity = LocalActivity.current as? ComponentActivity
    val openedFor = remember { accountId }
    var link by rememberSaveable { mutableStateOf(activity?.intent?.appLink()) }

    DisposableEffect(activity) {
        val listener = Consumer<Intent> { intent -> intent.appLink()?.let { link = it } }
        activity?.addOnNewIntentListener(listener)
        onDispose { activity?.removeOnNewIntentListener(listener) }
    }

    SideEffect(activity, link) { activity?.intent?.data = link?.toUri() }

    return link.takeIf { accountId == openedFor } to { link = null }
}

private fun Intent.appLink() = dataString?.takeIf { link ->
    action == Intent.ACTION_VIEW && (socialDestination(link) != null || offeredRepository(link) != null)
}
