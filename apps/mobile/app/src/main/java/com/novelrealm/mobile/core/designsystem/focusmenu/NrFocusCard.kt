package com.novelrealm.mobile.core.designsystem.focusmenu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.elevation.NrElevation
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.keyboard.nrOverlayFocus
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.menu.previewMenuSurface
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

private val GAP = 14.dp
private val CORNER = RoundedCornerShape(14.dp)
private val MENU = 236.dp
private val menuSurface = previewMenuSurface.copy(shape = NrShape.large)

/** The long press of a picture too small to judge where it stands: its [title] and what can be done with it. */
@Immutable
data class NrFocusCardSpec(val expanded: Boolean, val title: String, val actions: List<NrMenuItemSpec>)

/**
 * The [picture] larger, in the middle of the dimmed screen, over its actions. The picture sets its own size, and the
 * caller keeps it until the card has left, a moment after [NrFocusCardSpec.expanded] turns false. In a window too low
 * for both, the actions keep their room and the picture its top.
 */
@Composable
fun NrFocusCard(spec: NrFocusCardSpec, onDismiss: () -> Unit, modifier: Modifier = Modifier,
    picture: @Composable () -> Unit) {
    val haptics = rememberNrHaptics()
    val motion = materialAppearance().motion
    val lift = remember { FocusLift(spec.expanded) }

    LaunchedEffect(spec.expanded) {
        if (spec.expanded) lift.raise(motion, haptics) else lift.lower(motion)
    }

    if (!lift.shown) return

    FocusWindow(lift, spec.title, onDismiss) { grow ->
        Column(modifier.fillMaxSize().evenSafeDrawing().padding(NrSpace.lg).nrOverlayFocus(),
            Arrangement.spacedBy(GAP, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Box(grow.weight(1f, fill = false).clearAndSetSemantics {}.shadow(NrElevation.menu, CORNER).clip(CORNER)) {
                picture()
            }

            FocusActions(FocusActionsSpec(spec.actions, surface = menuSurface), onDismiss, grow.width(MENU))
        }
    }
}

/** Clear of the bars of the system, by as much at the foot as at the head: the middle left is that of the screen. */
@Composable
private fun Modifier.evenSafeDrawing(): Modifier {
    val bars = WindowInsets.safeDrawing.asPaddingValues()
    val rim = maxOf(bars.calculateTopPadding(), bars.calculateBottomPadding())

    return padding(vertical = rim).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
}
