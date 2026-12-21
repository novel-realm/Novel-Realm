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
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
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
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceRole
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.theme.AccentPalette
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.feature.auth.session.SessionNavigation
import com.novelrealm.mobile.feature.auth.stage.AuthScreen
import com.novelrealm.mobile.feature.messages.entry.MessageSessionScreen
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute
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
    val socialLink = rememberSocialLink()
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
    val appearance = NrAppearance(darkTheme, AccentPalette.named(uiState.accent.id), systemMotion(),
        palette.copy(seed = seed))

    NovelRealmTheme(appearance) {
        NrSurface(NrSurfaceSpec(NrSurfaceRole.Canvas, NrShape.none), modifier.fillMaxSize()) {
            SessionNavigation(uiState.isSignedIn, uiState.accountId, signedOut = {
                AppStatePanel(immersive = false) {
                    NrScreen(NrFrame.Detail()) { padding -> AuthScreen(Modifier.padding(padding)) }
                }
            }) { discardNavigation ->
                MessageSessionScreen()
                ReportPanel(uiState.accountId)
                AppNavHost(RootNavigation(
                    onLogout = {
                        discardNavigation()
                        viewModel.onAction(AppRootAction.SignOut)
                    },
                    socialLink = socialLink.value,
                    consumeLink = { socialLink.value = null },
                    pendingTarget = uiState.pendingTarget,
                    openNotice = { viewModel.onAction(AppRootAction.OpenNotification(it)) },
                    onOpenTarget = { target -> viewModel.onAction(AppRootAction.NotificationOpened(target)) },
                ), this@NovelRealmTheme)
            }

            val terms by viewModel.terms.collectAsStateWithLifecycle()
            terms?.let { CommunityTermsPanel(it, viewModel::acceptRules) }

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
internal fun AppSystemBars(dark: Boolean) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current

    DisposableEffect(window, view, dark) {
        val bars = WindowCompat.getInsetsController(window, view)
        val oldStatus = bars.isAppearanceLightStatusBars
        val oldNavigation = bars.isAppearanceLightNavigationBars
        bars.isAppearanceLightStatusBars = !dark
        bars.isAppearanceLightNavigationBars = !dark

        onDispose {
            bars.isAppearanceLightStatusBars = oldStatus
            bars.isAppearanceLightNavigationBars = oldNavigation
        }
    }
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

@Composable
internal fun rememberSocialLink(): MutableState<String?> {
    val activity = LocalActivity.current as? ComponentActivity
    val link = rememberSaveable { mutableStateOf(activity?.intent?.socialLink()) }
    DisposableEffect(activity) {
        val listener = Consumer<Intent> { intent -> intent.socialLink()?.let { link.value = it } }
        activity?.addOnNewIntentListener(listener)
        onDispose { activity?.removeOnNewIntentListener(listener) }
    }

    return link
}

private fun Intent.socialLink() = dataString?.takeIf { action == Intent.ACTION_VIEW && socialDestination(it) != null }
