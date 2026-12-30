package com.novelrealm.mobile.feature.forge.frame

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import com.novelrealm.mobile.core.designsystem.editor.NrEditorGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.ui.card.alone.AloneRoom
import com.novelrealm.mobile.feature.forge.stage.StageRoom

private const val PANEL_GROWTH = 0.5f

/** What the bars of the phone and its keyboard take from the window. */
@Immutable
internal data class ForgeInsets(val top: Dp, val bottom: Dp, val keyboard: Dp)

/**
 * Where the parts of the editor stand in a [window]. The tools keep their size and the card takes what they leave; the
 * keyboard lifts the panel over the dock.
 */
@Immutable
internal class ForgeFrame(private val window: DpSize, insets: ForgeInsets, private val density: Density) {
    val top: Dp = insets.top
    val dockFoot: Dp = insets.bottom + NrSpace.sm
    val dock: Dp = NrEditorGeometry.dockIcon + with(density) { NrEditorGeometry.dockLabel.toDp() }
    val panelFoot: Dp = maxOf(dockFoot + dock + NrEditorGeometry.dockGap, insets.keyboard)
    val panel: Dp = run {
        val room = window.height - top - NrEditorGeometry.stageTop - NrEditorGeometry.panelGap - panelFoot
        val wanted = NrEditorGeometry.panelHeight * (1 + (density.fontScale - 1).coerceAtLeast(0f) * PANEL_GROWTH)

        // In a short split window the scrollable tools can share the remaining height with the card.
        val minimum = minOf(NrEditorGeometry.panelMinimum, maxOf(NrSize.touch, room / 2))

        (room - NrEditorGeometry.stageMinimum).coerceIn(minimum, wanted)
    }

    /** The room of the card, the buttons under it alone being [foot] pixels high. */
    fun stage(foot: Int): StageRoom = with(density) {
        val width = window.width.toPx()
        val inset = NrEditorGeometry.stageInset.toPx()
        val bottom = (window.height - panelFoot - panel - NrEditorGeometry.panelGap).toPx()
        val tools = Rect(inset, (top + NrEditorGeometry.stageTop).toPx(), width - inset, bottom)
        val height = window.height.toPx()

        StageRoom(tools, AloneRoom(Size(width, height), top.toPx()..height - foot, this))
    }
}

/** The frame of the window; [lifted] says whether the keyboard writes in the editor itself. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoxWithConstraintsScope.forgeFrame(lifted: Boolean): ForgeFrame {
    val density = LocalDensity.current
    val top = WindowInsets.statusBarsIgnoringVisibility.union(WindowInsets.displayCutout).getTop(density)
    val bottom = WindowInsets.navigationBars.getBottom(density)
    val keyboard = if (lifted) WindowInsets.ime.getBottom(density) else 0
    val insets = with(density) { ForgeInsets(top.toDp(), bottom.toDp(), keyboard.toDp()) }

    return ForgeFrame(DpSize(maxWidth, maxHeight), insets, density)
}
