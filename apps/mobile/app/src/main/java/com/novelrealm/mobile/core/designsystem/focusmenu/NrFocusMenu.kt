package com.novelrealm.mobile.core.designsystem.focusmenu

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.doOnPreDraw
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.keyboard.nrOverlayFocus
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import com.novelrealm.mobile.core.designsystem.menu.MenuGeometry
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuRow
import com.novelrealm.mobile.core.designsystem.menu.previewMenuSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import kotlin.math.roundToInt

private const val CLOSED_SCALE = 0.8f
private const val LIFTED_SCALE = 0.02f
private const val LEAST_COPY_SHARE = 0.4f
private const val FOCUS_MENU_GAPS = 3

/**
 * The actions a long press offers on an item, under an optional [header] such as the time a message was sent, and the
 * [accessory] that floats above the lifted item, such as quick reactions.
 */
data class NrFocusMenuSpec(val expanded: Boolean, val actions: List<NrMenuItemSpec>, val header: String? = null,
    val accessory: (@Composable () -> Unit)? = null)

/** Where the lifted item shows in the window, at its full height, and the room the bars leave around it. */
private data class FocusFrame(val bounds: Rect, val top: Int, val bottom: Int, val gap: Int, val edge: Int)

/** What the overlay shows: the menu, how it closes, and the item it lifts a copy of. */
private data class FocusContent(val spec: NrFocusMenuSpec, val dismiss: () -> Unit,
    val target: @Composable () -> Unit)

/**
 * The long press of a chat: the screen dims, a copy of [target] lifts where it was, the spec's accessory floats above
 * it and the menu under it, both on the copy's side of the window and never under the finger. The caller opens it from
 * a long click and also exposes each action to accessibility services on [target].
 */
@Composable
fun NrFocusMenu(spec: NrFocusMenuSpec, onDismiss: () -> Unit, modifier: Modifier = Modifier,
    target: @Composable () -> Unit) {
    val haptics = rememberNrHaptics()
    val motion = materialAppearance().motion
    val lift = remember { FocusLift(spec.expanded) }
    var bounds by remember { mutableStateOf<Rect?>(null) }

    LaunchedEffect(spec.expanded) {
        if (spec.expanded) lift.raise(motion, haptics) else lift.lower(motion)
    }

    Box(modifier.onGloballyPositioned { bounds = Rect(it.boundsInWindow().topLeft, it.size.toSize()) }
        .alpha(if (lift.covered) 0f else 1f)) { target() }

    val at = bounds

    if (lift.shown && at != null) {
        val density = LocalDensity.current
        val frame = FocusFrame(at, WindowInsets.statusBars.getTop(density),
            WindowInsets.navigationBars.getBottom(density), with(density) { NrSpace.sm.roundToPx() },
            with(density) { NrSpace.lg.roundToPx() })

        FocusOverlay(frame, lift, FocusContent(spec, onDismiss, target))
    }
}

@Composable
private fun FocusOverlay(frame: FocusFrame, lift: FocusLift, content: FocusContent) {
    val progress = lift.progress
    val actionsTitle = stringResource(R.string.kit_menu_actions_title)

    val (spec, dismiss, target) = content
    val scale = materialAppearance().motion == NrMotion.Full
    val grow = Modifier.graphicsLayer {
        val shown = progress.value
        alpha = shown.coerceIn(0f, 1f)

        if (scale) {
            scaleX = CLOSED_SCALE + (1 - CLOSED_SCALE) * shown
            scaleY = scaleX
        }
    }

    Dialog(dismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val above = remember { FocusRequester() }
        val below = remember { FocusRequester() }

        ClearWindowDim()
        CoverOnceDrawn(lift)
        Box(Modifier.fillMaxSize().semantics { paneTitle = spec.header ?: actionsTitle }) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                .background(materialColors().scrim)
                .focusProperties { canFocus = false }
                .clickable(remember { MutableInteractionSource() }, null,
                    onClickLabel = stringResource(R.string.common_close), onClick = dismiss))
            FocusLayout(frame, { lift.travel.value }) {
                Box(Modifier.skipPreview(above, below)) { LiftedCopy(frame, progress, scale, target) }
                Box(grow.focusRequester(above)) { spec.accessory?.invoke() }
                Box(grow.focusRequester(below)) { FocusCard(spec, dismiss) }
            }
        }
    }
}

/** The copy can contain nested buttons. Cross it between the reactions and the actions without entering it. */
private fun Modifier.skipPreview(above: FocusRequester, below: FocusRequester) = focusProperties {
    onEnter = {
        val moved = when (requestedFocusDirection) {
            FocusDirection.Up -> above.requestFocus()
            FocusDirection.Down -> below.requestFocus()
            else -> false
        }

        if (!moved) cancelFocusChange()
    }
}.focusGroup()

/** The dialog window only carries the overlay: the scrim fades in with it instead of the platform's dim. */
@Composable
private fun ClearWindowDim() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window

    SideEffect(window) {
        window?.setDimAmount(0f)
        window?.setWindowAnimations(0)
    }
}

/** The item under the overlay stays until its copy is on screen: the window of the overlay takes frames to come. */
@Composable
private fun CoverOnceDrawn(lift: FocusLift) {
    val view = LocalView.current

    DisposableEffect(view, lift) {
        val covered = { view.post { lift.cover() }; Unit }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            view.viewTreeObserver.registerFrameCommitCallback(covered)
        } else view.doOnPreDraw { covered() }

        onDispose {}
    }
}

@Composable
private fun LiftedCopy(frame: FocusFrame, progress: Animatable<Float, *>, scale: Boolean,
    target: @Composable () -> Unit) {
    val density = LocalDensity.current
    val width = with(density) { frame.bounds.width.toDp() }

    Box(Modifier.width(width).clearAndSetSemantics {}.graphicsLayer {
        if (scale) {
            scaleX = 1 + LIFTED_SCALE * progress.value.coerceIn(0f, 1f)
            scaleY = scaleX
        }
    }.clipToBounds().pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }) {
        Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true)) { target() }
    }
}

/**
 * Places the copy at its bounds, the accessory above and the card below, which go together, as far as [travel] says,
 * to where they fit the window. The copy is whole when the two leave it the room, else cut at its foot.
 */
@Composable
private fun FocusLayout(frame: FocusFrame, travel: () -> Float, content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxSize().nrOverlayFocus()) { measurables, constraints ->
        val window = constraints.maxHeight
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val bar = measurables[1].measure(loose)
        val above = if (bar.height > 0) bar.height + frame.gap else 0
        val safeHeight = window - frame.top - frame.bottom

        val leastCopy = minOf(frame.bounds.height.toInt(), (window * LEAST_COPY_SHARE).toInt())
        val card = measurables[2].measure(loose.copy(
            maxWidth = (constraints.maxWidth - 2 * frame.edge).coerceAtLeast(0),
            maxHeight = focusRoom(safeHeight, leastCopy, above, frame.gap),
        ))

        val copy = measurables[0].measure(Constraints(maxWidth = frame.bounds.width.toInt(),
            maxHeight = maxOf(leastCopy, focusRoom(safeHeight, card.height, above, frame.gap))))

        val from = frame.bounds.top.toInt()
        val shift = fitShift(from - above, from + copy.height + frame.gap + card.height,
            frame.top + frame.gap, window - frame.bottom - frame.gap)
        val end = frame.bounds.center.x > constraints.maxWidth / 2

        layout(constraints.maxWidth, window) {
            val top = from + (shift * travel()).roundToInt()

            copy.place(frame.bounds.left.toInt(), top)
            bar.place(sideX(frame, end, bar.width, constraints.maxWidth), top - above)
            card.place(sideX(frame, end, card.width, constraints.maxWidth), top + copy.height + frame.gap)
        }
    }
}

/** How far a block from [start] to [end] must move to sit between [min] and [max]; the top wins when it cannot. */
internal fun fitShift(start: Int, end: Int, min: Int, max: Int): Int = when {
    start < min -> min - start
    end > max -> (max - end).coerceAtLeast(min - start)
    else -> 0
}

private fun sideX(frame: FocusFrame, end: Boolean, width: Int, window: Int): Int {
    val wanted = if (end) frame.bounds.right.toInt() - width else frame.bounds.left.toInt()

    return wanted.coerceIn(frame.edge, (window - frame.edge - width).coerceAtLeast(frame.edge))
}

/**
 * The height left to the copy or to the actions beside the [other] of the two: there is a gap above the lifted group,
 * one above the actions, and one above the navigation bar.
 */
internal fun focusRoom(safeHeight: Int, other: Int, accessory: Int, gap: Int): Int =
    (safeHeight - other - accessory - gap * FOCUS_MENU_GAPS).coerceAtLeast(0)

@Composable
private fun FocusCard(spec: NrFocusMenuSpec, dismiss: () -> Unit) {
    NrSurface(previewMenuSurface, Modifier.widthIn(MenuGeometry.previewMinWidth, MenuGeometry.previewMaxWidth)) {
        Column(Modifier.width(IntrinsicSize.Max).verticalScroll(rememberScrollState()).padding(vertical = NrSpace.sm)) {
            spec.header?.let {
                NrText(NrTextRole.Meta, it, Modifier.padding(horizontal = NrSpace.lg, vertical = NrSpace.md),
                    NrTextOptions(color = MaterialTheme.colorScheme.onSurfaceVariant))
            }

            spec.actions.forEach { action -> NrMenuRow(action, dismiss) }
        }
    }
}
