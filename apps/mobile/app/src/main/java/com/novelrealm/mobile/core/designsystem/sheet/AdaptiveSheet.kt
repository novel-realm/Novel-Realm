// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.sheet

import android.app.Dialog as AndroidDialog
import android.view.KeyEvent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import com.novelrealm.mobile.core.designsystem.appbar.LocalPageColor
import com.novelrealm.mobile.core.designsystem.appbar.LocalStatusBarTint
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.sheetmotion.SlidingSheet
import com.novelrealm.mobile.core.designsystem.sheetmotion.rememberSheetExit
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.spacing.isTabletLayout
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import kotlinx.coroutines.flow.first

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdaptiveSheet(onDismissRequest: () -> Unit, modifier: Modifier = Modifier, enableImplicitDismiss: Boolean = true,
    content: @Composable () -> Unit) =
    AdaptiveSheetSurface(rememberSheetExit(onDismissRequest), SheetAnchors(enableImplicitDismiss), modifier, content)

/** A sheet whose screen or whose buttons hold the [exit]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NrAppearance.AdaptiveSheet(exit: NrSheetExit, modifier: Modifier = Modifier,
    content: @Composable () -> Unit) {
    this.AdaptiveSheetSurface(exit, SheetAnchors(dismissible = true), modifier, content)
}

/**
 * A sheet without title that opens at half the height and expands to full on a drag, on a scroll of its content, or
 * when [expanded] turns true, as when a search field takes the focus.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NrAppearance.PartialSheet(exit: NrSheetExit, expanded: Boolean, modifier: Modifier = Modifier,
    content: @Composable () -> Unit) {
    this.AdaptiveSheetSurface(exit, SheetAnchors(dismissible = true, partial = true, expanded), modifier, content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdaptiveSheetSurface(exit: NrSheetExit, anchors: SheetAnchors, modifier: Modifier = Modifier,
    content: @Composable () -> Unit) =
    materialAppearance().AdaptiveSheetSurface(exit, anchors, modifier, content)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NrAppearance.AdaptiveSheetSurface(exit: NrSheetExit, anchors: SheetAnchors,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit) {
    val dismiss by rememberUpdatedState(exit.close)
    val dismissible by rememberUpdatedState(anchors.dismissible)
    val dismissSheet = remember { { if (dismissible) dismiss() } }
    val currentContent by rememberUpdatedState(content)
    val sheetContent = remember { movableContentOf {
        val sheet = MaterialTheme.colorScheme.surfaceContainerHigh

        DialogSystemBars(this@AdaptiveSheetSurface.dark, sheet.toArgb())
        CompositionLocalProvider(LocalPageColor provides sheet, LocalStatusBarTint provides null) { currentContent() }
    } }

    if (isTabletLayout()) {
        Dialog(dismissSheet, DialogProperties(dismissOnBackPress = anchors.dismissible,
            dismissOnClickOutside = anchors.dismissible, usePlatformDefaultWidth = false)) {
            val frame = modifier.widthIn(max = NrLayout.sheetWidth).fillMaxWidth()

            Surface(frame.padding(vertical = NrSpace.lg).imePadding(), shape = NrShape.hero,
                color = MaterialTheme.colorScheme.surfaceContainerHigh, content = sheetContent)
        }
    } else BottomSheet(exit.closing(dismissSheet), anchors, modifier, sheetContent)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BottomSheet(exit: NrSheetExit, anchors: SheetAnchors, modifier: Modifier = Modifier,
    content: @Composable () -> Unit) {
    val dismissible by rememberUpdatedState(anchors.dismissible)
    val state = rememberBottomSheetState(SheetValue.Hidden, anchors.stops,
        confirmValueChange = { dismissible || it != SheetValue.Hidden })
    LaunchedEffect(state, anchors.expanded) {
        if (anchors.partial && anchors.expanded) {
            snapshotFlow { state.currentValue }.first { it != SheetValue.Hidden }
            state.expand()
        }
    }

    ModalBottomSheet(onDismissRequest = exit.close, modifier = modifier.statusBarsPadding(),
        sheetState = state, sheetMaxWidth = NrLayout.sheetWidth,
        shape = NrShape.sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, dragHandle = null,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = anchors.dismissible)) {
        SlidingSheet(state, exit.hold) {
            BottomSheetEscape(remember(exit.hold, exit.close) { { if (dismissible) exit.leave() } })
            SheetEntrance(state) { Column(Modifier.fillMaxWidth()) { content() } }
        }
    }
}

/**
 * Resumes the content once the sheet is in place, as a screen at the end of its entrance: a keyboard that rises while
 * the sheet is still coming leaves Back to the sheet, and one press closes both.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetEntrance(state: SheetState, content: @Composable () -> Unit) {
    val coming by remember(state) { derivedStateOf { state.currentValue == SheetValue.Hidden } }
    val owner = rememberLifecycleOwner(if (coming) Lifecycle.State.STARTED else Lifecycle.State.RESUMED)

    CompositionLocalProvider(LocalLifecycleOwner provides owner, content = content)
}

/** A bottom sheet opened by touch has no focused child to receive the first key. */
@Composable
private fun BottomSheetEscape(dismiss: () -> Unit) {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    val dialog = window?.callback as? AndroidDialog ?: return

    DisposableEffect(dialog, dismiss) {
        dialog.setOnKeyListener { _, key, event ->
            if (key != KeyEvent.KEYCODE_ESCAPE) return@setOnKeyListener false

            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) dismiss()

            true
        }

        onDispose { dialog.setOnKeyListener(null) }
    }
}

@Composable
internal fun DialogSystemBars(dark: Boolean, navigationColor: Int?) {
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window ?: return
    DisposableEffect(window, view, dark, navigationColor) {
        val bars = WindowCompat.getInsetsController(window, view)
        val status = bars.isAppearanceLightStatusBars
        val navigation = bars.isAppearanceLightNavigationBars
        val color = window.navigationBarColor

        bars.isAppearanceLightStatusBars = !dark
        bars.isAppearanceLightNavigationBars = !dark
        navigationColor?.let { window.navigationBarColor = it }
        onDispose {
            bars.isAppearanceLightStatusBars = status
            bars.isAppearanceLightNavigationBars = navigation

            if (navigationColor != null) window.navigationBarColor = color
        }
    }
}

internal data class SheetAnchors(val dismissible: Boolean, val partial: Boolean = false, val expanded: Boolean = true) {
    /** Where the sheet settles: a partial sheet stops at half the height on the way up and down, others open full. */
    @OptIn(ExperimentalMaterial3Api::class)
    val stops: Set<SheetValue>
        get() = if (partial) setOf(SheetValue.Hidden, SheetValue.PartiallyExpanded, SheetValue.Expanded)
            else setOf(SheetValue.Hidden, SheetValue.Expanded)
}
