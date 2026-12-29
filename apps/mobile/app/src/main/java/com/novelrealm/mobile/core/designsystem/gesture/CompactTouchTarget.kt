package com.novelrealm.mobile.core.designsystem.gesture

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.isSpecified
import com.novelrealm.mobile.core.designsystem.spacing.NrSize

/**
 * Lays a control out at [visualHeight] (and [visualWidth] when given) while its touch target keeps [NrSize.touch]: the
 * control is measured at least that large, then centred on the smaller box it reports, overflowing it equally on each
 * side. A dense row of actions thus stays dense while every target stays 48 dp. Compose still delivers touches to the
 * overflow as long as nothing between it and the root clips.
 */
fun Modifier.compactTouchTarget(visualHeight: Dp, visualWidth: Dp = Dp.Unspecified): Modifier =
    layout { measurable, constraints ->
        val touch = NrSize.touch.roundToPx()
        val compactWidth = visualWidth.isSpecified
        val placeable = measurable.measure(
            constraints.copy(
                minWidth = if (compactWidth) touch.coerceAtMost(constraints.maxWidth) else constraints.minWidth,
                minHeight = touch.coerceAtMost(constraints.maxHeight),
            ),
        )

        val height = reported(placeable.height, visualHeight.roundToPx(), touch)
        val width = if (compactWidth) reported(placeable.width, visualWidth.roundToPx(), touch) else placeable.width

        layout(constraints.constrainWidth(width), constraints.constrainHeight(height)) {
            placeable.place((width - placeable.width) / 2, (height - placeable.height) / 2)
        }
    }

/** The size given to the parent: the visual one, or the measured one less the overflow when the content is larger. */
private fun reported(measured: Int, visual: Int, touch: Int): Int = maxOf(visual, measured - (touch - visual))

/** Whether a screen reader explores the screen, watched by one listener for the whole process, never by one per row. */
internal object TouchExploration {
    private var watched: Pair<AccessibilityManager, State<Boolean>>? = null

    fun active(context: Context): Boolean {
        val manager = context.applicationContext.getSystemService(AccessibilityManager::class.java) ?: return false
        val current = watched?.takeIf { it.first === manager }?.second

        return (current ?: watch(manager)).value
    }

    private fun watch(manager: AccessibilityManager): State<Boolean> {
        val active = mutableStateOf(manager.isTouchExplorationEnabled)

        manager.addTouchExplorationStateChangeListener { active.value = it }

        watched = manager to active

        return active
    }
}
