package com.novelrealm.mobile.feature.socialfeed.bubblemotion

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.LayerOutsets
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.util.lerp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.brand.NrQuill
import com.novelrealm.mobile.core.designsystem.elevation.NrElevation
import com.novelrealm.mobile.core.designsystem.keyboard.drawerKeyboardPadding
import com.novelrealm.mobile.core.designsystem.shape.NrComposerShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleDock

private const val SHADE = 0.55f

@Composable
internal fun BubbleSurface(motion: BubbleMotion, dock: BubbleDock, toggle: () -> Unit,
    editor: @Composable () -> Unit) {
    val open = dock.blocked
    val colors = MaterialTheme.colorScheme
    val progress = motion.opening
    val shape = NrComposerShape(progress)
    val action = if (open) {
        val title = stringResource(R.string.feed_publish_description)

        Modifier.semantics {
            paneTitle = title
            isTraversalGroup = true
        }.pointerInput(Unit) { detectTapGestures {} }
    } else Modifier.clickable(role = Role.Button, onClick = toggle)

    if (open) Scrim(progress, toggle)

    val bars = WindowInsets.navigationBars
    val clearance = with(LocalDensity.current) { NrSpace.sm.roundToPx() }
    val lift = animateIntAsState(dock.notices.height + clearance, materialAppearance().motion.effect(),
        label = "disc lift")
    val fill = lerp(colors.primary, colors.surfaceContainerHighest, progress)
    val edge = colors.outlineVariant.copy(alpha = progress)

    val surface = Modifier.drawerKeyboardPadding(motion.drawerInset).windowInsetsPadding(WindowInsets.safeDrawing)
        .atDock({ maxOf(dock.bottom, lift.value) }, motion, bars).cacheDisc(open).shadow(NrElevation.modal, shape)
        .background(fill, shape).border(NrLayout.hairline, edge, shape)
        .then(action).morph(motion)

    Box(surface, contentAlignment = Alignment.CenterEnd) {
        if (open) {
            CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides colors.onSurfaceVariant) {
                Box(Modifier.alpha(progress)) { editor() }
            }
        }

        if (progress < 1f) Box(Modifier.size(NrSize.field).alpha(1f - progress), Alignment.Center) {
            NrQuill(NrSize.iconState, tint = colors.onPrimary,
                description = if (open) null else stringResource(R.string.feed_publish_description))
        }
    }
}

// Keep the quill and the shadow of its pointed outline in one small layer while the feed scrolls.
private fun Modifier.cacheDisc(open: Boolean): Modifier = if (open) this else graphicsLayer {
    compositingStrategy = CompositingStrategy.Offscreen
    outsets = LayerOutsets(NrSpace.lg)
}

/** Measure the editor at its reading width even while only the last few pixels of it are visible. */
private fun Modifier.morph(motion: BubbleMotion) = layout { measurable, constraints ->
    val diameter = NrSize.field.roundToPx()
    val compact = minOf(constraints.maxWidth, NrSocialGeometry.focusedWidth.roundToPx())
    val body = measurable.measure(if (motion.full) constraints else constraints.copy(maxWidth = compact))
    val width = lerp(diameter, constraints.maxWidth, motion.opening)
    val height = lerp(diameter, body.height, motion.opening)

    val start = if (width < body.width) width - body.width else (width - body.width) / 2

    layout(width, height) { body.placeRelative(start, (height - body.height) / 2) }
}

private fun Modifier.atDock(rest: () -> Int, motion: BubbleMotion, bars: WindowInsets) = layout { child, limits ->
    val margin = NrSpace.sm.roundToPx()
    val bottom = (rest() - bars.getBottom(this)).coerceAtLeast(margin)
    val width = (limits.maxWidth - margin * 2).coerceAtLeast(0)
    val compact = minOf(width, NrSocialGeometry.focusedWidth.roundToPx())
    val maximum = lerp(compact, width, motion.stretch)
    val height = (limits.maxHeight - margin * 2).coerceAtLeast(0)
    val panel = child.measure(Constraints(maxWidth = maximum, maxHeight = height))
    val end = lerp(NrSpace.lg.roundToPx(), (limits.maxWidth - maximum) / 2, motion.opening)
    val gap = lerp(bottom, margin, motion.opening)

    layout(limits.maxWidth, limits.maxHeight) {
        panel.placeRelative(limits.maxWidth - panel.width - end, limits.maxHeight - panel.height - gap)
    }
}

@Composable
private fun Scrim(progress: Float, close: () -> Unit) {
    val dismiss by rememberUpdatedState(close)

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = SHADE * progress))
        .pointerInput(Unit) { detectTapGestures { dismiss() } })
}
