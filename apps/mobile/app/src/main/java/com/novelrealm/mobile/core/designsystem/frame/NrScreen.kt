// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.

package com.novelrealm.mobile.core.designsystem.frame

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.appbar.AppBarTitle
import com.novelrealm.mobile.core.designsystem.appbar.LocalStatusBarTint
import com.novelrealm.mobile.core.designsystem.appbar.StatusBarTint
import com.novelrealm.mobile.core.designsystem.connectivity.networkAvailable
import com.novelrealm.mobile.core.designsystem.motion.platformMotion
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.refresh.PullRefresh
import com.novelrealm.mobile.core.designsystem.refresh.PullRefreshSpec
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldOptions
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

@Composable
fun NrScreen(
    frame: NrFrame,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) = NrScreen(frame, NrScreenFeedback.Ready, modifier, content)

@Composable
fun NrScreen(
    frame: NrFrame,
    feedback: NrScreenFeedback,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    when (frame) {
        is NrFrame.Immersive -> NrImmersiveFrame(frame, feedback, modifier, content)
        is NrFrame.Sheet -> NrSheetFrame(frame, feedback, modifier, content)
        is NrFrame.Page -> StandardFrame(frame, feedback, modifier, content)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StandardFrame(
    frame: NrFrame.Page,
    feedback: NrScreenFeedback,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    val bar = frame.topBar
    val hero = bar != null && bar.mode != NrBarMode.Fixed
    val colors = MaterialTheme.colorScheme
    // The bars' own size even while hidden: the reader hides them, and as they come back over the page left under it,
    // a padding that followed them would lay the whole page out again at every frame, sliding it down.
    val viewport = if (frame is NrFrame.Tab && frame.keyboardOverlay) WindowInsets.displayCutout
        else WindowInsets.safeDrawing
    val safe = viewport.union(WindowInsets.systemBarsIgnoringVisibility)
    val bottomColor = if (frame.bottomBar == null) colors.background else colors.surface
    val own = remember { StatusBarTint() }
    val tint = LocalStatusBarTint.current ?: own
    val clear = feedback.shownBanner(!networkAvailable()) == null
    val overlays = hero && clear
    val underStatusBar = hero || (clear && (frame as? NrFrame.Detail)?.underStatusBar == true)
    val topSides =
        if (underStatusBar) WindowInsetsSides.Horizontal else WindowInsetsSides.Top + WindowInsetsSides.Horizontal

    val bars = ScaffoldBars(
        topBar = { behavior -> PageHeader(bar, behavior, feedback, overlays) },
        bottomBar = { frame.bottomBar?.invoke() },
        snackbarHost = {
            feedback.notices?.let { queue ->
                NrSnackbarHost(queue, Modifier.padding(bottom = feedback.bottomObstruction),
                    motion = feedback.appearance?.motion ?: platformMotion())
            }
        },
    )

    val canvas = colors.background
    val strip = Modifier.drawBehind {
        drawRect(canvas)
        tint.color.takeIf { it.isSpecified }?.let { drawRect(it) }
    }

    CompositionLocalProvider(LocalStatusBarTint provides tint) {
        Scaffold(modifier.fillMaxSize().then(strip).windowInsetsPadding(safe.only(topSides))
            .background(bottomColor).windowInsetsPadding(safe.only(WindowInsetsSides.Bottom)), bars = bars,
            options = ScaffoldOptions(contentWindowInsets = WindowInsets(0), containerColor = canvas,
                contentColor = colors.onSurface)) { measured ->
            Box(Modifier.fillMaxSize().consumeWindowInsets(measured)) {
                FramePage(frame, feedback, pagePadding(measured, feedback, overlays), content)
            }
        }
    }
}

@Composable
private fun FramePage(frame: NrFrame.Page, feedback: NrScreenFeedback, padding: PaddingValues,
    content: @Composable (PaddingValues) -> Unit) {
    val key = (frame as? NrFrame.Detail)?.listRestorationKey

    if (key == null) {
        FrameRegion(feedback, padding, content)
    } else {
        val holder = rememberSaveableStateHolder()
        FrameRegion(feedback, padding) { insets ->
            holder.SaveableStateProvider(key) { content(insets) }
        }
    }
}

private fun pagePadding(measured: PaddingValues, feedback: NrScreenFeedback, overlays: Boolean): PaddingValues =
    PaddingValues(
        top = if (overlays) NrSpace.none else measured.calculateTopPadding(),
        bottom = measured.calculateBottomPadding() + feedback.bottomObstruction,
    )

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PageHeader(bar: NrTopBarSpec?, behavior: TopAppBarScrollBehavior, feedback: NrScreenFeedback,
    overlays: Boolean) {
    Column {
        if (bar != null) {
            val look = heroBarLook(if (overlays) bar.mode else NrBarMode.Fixed)
            // A hero page draws under the status bar, so its bar keeps the status bar's height itself, banner or not.
            val insets = if (bar.mode == NrBarMode.Fixed) WindowInsets(0) else WindowInsets.statusBarsIgnoringVisibility
            AppBar(titleContent = { AppBarTitle(bar.title, Modifier.alpha(look.titleAlpha)) }, options =
                AppBarOptions(navigateUp = bar.onBack, actions = { bar.actions() }, scrollBehavior = behavior,
                    backgroundColor = look.background, windowInsets = insets, contentColor = look.content)
                    .closing(bar.closing))
        }

        FrameBanner(feedback)
    }
}

@Composable
internal fun FrameBanner(feedback: NrScreenFeedback) {
    feedback.shownBanner(!networkAvailable())?.let { NrInlineMessage(it) }
}

@Composable
internal fun FrameRegion(
    feedback: NrScreenFeedback,
    padding: PaddingValues,
    content: @Composable (PaddingValues) -> Unit,
) {
    val refresh = feedback.refresh

    if (refresh == null) {
        NrContentState(feedback, padding, content)

        return
    }

    val trigger = { if (!refresh.inProgress) refresh.onRefresh() }
    val spec = PullRefreshSpec(refresh.inProgress, enabled = true, onRefresh = trigger,
        indicatorPadding = PaddingValues(top = padding.calculateTopPadding()))
    val refreshLabel = stringResource(R.string.kit_page_refresh_label)

    val actions = Modifier.fillMaxSize().semantics {
        customActions = if (refresh.inProgress) emptyList() else listOf(
            CustomAccessibilityAction(refreshLabel) {
                trigger()
                true
            },
        )
    }

    PullRefresh(spec, actions, feedback.appearance ?: materialAppearance()) {
        NrContentState(feedback, padding, content)
    }
}
