package com.novelrealm.mobile.core.designsystem.focusmenu

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.doOnPreDraw
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuRow
import com.novelrealm.mobile.core.designsystem.menu.previewMenuSurface
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialColors

private const val CLOSED_SCALE = 0.8f

/**
 * The window of a long press: the screen dims under a [title] a screen reader announces, and [content] shows over it
 * with the modifier that makes a part grow in. A touch beside it or Back calls [dismiss].
 */
@Composable
internal fun FocusWindow(lift: FocusLift, title: String, dismiss: () -> Unit,
    content: @Composable BoxScope.(grow: Modifier) -> Unit) {
    val progress = lift.progress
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
        ClearWindowDim()
        CoverOnceDrawn(lift)
        // The backdrop is read last: a screen reader opens on the actions rather than on what closes them.
        Box(Modifier.fillMaxSize().semantics {
            paneTitle = title
            isTraversalGroup = true
        }) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                .background(materialColors().scrim)
                .focusProperties { canFocus = false }
                .semantics { traversalIndex = 1f }
                .clickable(remember { MutableInteractionSource() }, null,
                    onClickLabel = stringResource(R.string.common_close), onClick = dismiss))
            content(grow)
        }
    }
}

/** What a long press offers: the [actions], under an optional [header], on a [surface]. */
@Immutable
internal data class FocusActionsSpec(val actions: List<NrMenuItemSpec>, val header: String? = null,
    val surface: NrSurfaceSpec = previewMenuSurface)

@Composable
internal fun FocusActions(spec: FocusActionsSpec, dismiss: () -> Unit, modifier: Modifier = Modifier) {
    NrSurface(spec.surface, modifier) {
        Column(Modifier.width(IntrinsicSize.Max).verticalScroll(rememberScrollState()).padding(vertical = NrSpace.sm)) {
            spec.header?.let {
                NrText(NrTextRole.Meta, it, Modifier.padding(horizontal = NrSpace.lg, vertical = NrSpace.md),
                    NrTextOptions(color = MaterialTheme.colorScheme.onSurfaceVariant))
            }

            spec.actions.forEach { action -> NrMenuRow(action, dismiss) }
        }
    }
}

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
