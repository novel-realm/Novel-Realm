package com.novelrealm.mobile.core.designsystem.frame

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.elevation.NrElevation
import com.novelrealm.mobile.core.designsystem.motion.NrBarEdge
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.motion.platformMotion
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceRole
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

@Composable
internal fun NrImmersiveFrame(
    frame: NrFrame.Immersive,
    feedback: NrScreenFeedback,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    val safe = WindowInsets.safeDrawing.union(WindowInsets.ime)
    val sides = Modifier.windowInsetsPadding(safe.only(WindowInsetsSides.Horizontal))

    Box(modifier.fillMaxSize().background(frame.background)) {
        val padding = PaddingValues(NrSpace.none)

        if (frame.foreground.isSpecified && feedback.phase != NrPhase.Content) {
            val owner = feedback.appearance ?: materialAppearance()
            val dark = frame.background.luminance() < frame.foreground.luminance()

            NovelRealmTheme(owner.copy(dark = dark)) {
                CompositionLocalProvider(LocalContentColor provides frame.foreground) {
                    NrContentState(feedback, padding, content)
                }
            }
        } else {
            NrContentState(feedback, padding, content)
        }

        // The bars include their insets in the slide and fade. With no bar, the messages still clear the system UI.
        Column(Modifier.align(Alignment.TopCenter)) {
            Box {
                Spacer(Modifier.windowInsetsTopHeight(safe))

                if (frame.chromeVisible) frame.topBar()
            }

            Box(sides) { FrameBanner(feedback) }
        }

        Column(Modifier.align(Alignment.BottomCenter)) {
            feedback.notices?.let { NrSnackbarHost(it, sides.padding(bottom = feedback.bottomObstruction),
                motion = feedback.appearance?.motion ?: platformMotion()) }

            Box {
                Spacer(Modifier.windowInsetsBottomHeight(safe))

                if (frame.chromeVisible) frame.bottomBar()
            }
        }
    }
}

@Composable
internal fun NrBarEdge.NrImmersiveBar(
    visible: Boolean,
    motion: NrMotion,
    background: Color,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(visible, enter = enter(motion), exit = exit(motion)) {
        Box(Modifier.fillMaxWidth().background(background).nrShieldPage().nrImmersiveBarPadding(this@NrImmersiveBar)) {
            content()
        }
    }
}

internal fun Modifier.nrShieldPage() = pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Modifier.nrImmersiveBarPadding(edge: NrBarEdge): Modifier {
    val side = if (edge == NrBarEdge.Top) WindowInsetsSides.Top else WindowInsetsSides.Bottom
    val safe = WindowInsets.safeDrawing.union(WindowInsets.systemBarsIgnoringVisibility)

    return windowInsetsPadding(safe.only(side + WindowInsetsSides.Horizontal))
}

@Composable
internal fun NrSheetFrame(
    frame: NrFrame.Sheet,
    feedback: NrScreenFeedback,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    val safe = WindowInsets.safeDrawing.union(WindowInsets.ime)
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val height = if (keyboard) NrSheetHeight.Expanded else frame.height
    val sizing = when (height) {
        NrSheetHeight.Partial -> Modifier.fillMaxHeight(0.62f)
        NrSheetHeight.Expanded -> Modifier.fillMaxHeight()
        NrSheetHeight.Content -> Modifier
    }

    Box(modifier.fillMaxWidth().windowInsetsPadding(safe), contentAlignment = Alignment.BottomCenter) {
        NrSurface(
            NrSurfaceSpec(NrSurfaceRole.Raised, NrShape.sheet, NrElevation.modal),
            Modifier.widthIn(max = NrLayout.sheetWidth).fillMaxWidth().then(sizing).semantics { paneTitle =
                frame.title },
        ) {
            Column {
                SheetHeading(frame)
                FrameBanner(feedback)
                Box(Modifier.weight(1f, fill = height != NrSheetHeight.Content)) {
                    FrameRegion(feedback, PaddingValues(horizontal = NrLayout.sheetInset), content)
                }

                feedback.notices?.let { NrSnackbarHost(it, motion = feedback.appearance?.motion ?: platformMotion()) }
            }
        }
    }
}

@Composable
private fun SheetHeading(frame: NrFrame.Sheet) {
    val colors = MaterialTheme.colorScheme

    Column(Modifier.fillMaxWidth().padding(top = NrSpace.sm), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(width = 36.dp, height = NrSpace.xs).background(colors.outline, NrShape.pill))
        Row(
            Modifier.fillMaxWidth().padding(start = NrLayout.sheetInset, end = NrSpace.sm),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NrSpace.sm),
        ) {
            NrText(NrTextRole.Title, frame.title, Modifier.weight(1f))
            NrIconButton(NrIconButtonSpec(stringResource(R.string.common_close), Icons.Outlined.Close), frame.onDismiss)
        }
    }
}
