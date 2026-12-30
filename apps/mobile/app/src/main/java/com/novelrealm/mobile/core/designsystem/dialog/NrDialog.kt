package com.novelrealm.mobile.core.designsystem.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.DialogProperties
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceRole
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

/** A null [onDismissRequest] leaves only the explicit actions, as when a migration is running. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NrDialog(title: String, onDismissRequest: (() -> Unit)?, modifier: Modifier = Modifier,
    content: @Composable () -> Unit) {
    val dismissible = onDismissRequest != null
    val properties = DialogProperties(dismissOnBackPress = dismissible, dismissOnClickOutside = dismissible)

    BasicAlertDialog(onDismissRequest = { onDismissRequest?.invoke() }, properties = properties) {
        NrDialogPane(title, modifier, content)
    }
}

/** What a dialog to write in is for, and how far it stands from the edges. */
data class NrWritingFrame(val title: String, val side: Dp)

/** A dialog to write in: it takes the width of the screen but for the two sides of its [frame]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NrWritingDialog(frame: NrWritingFrame, onDismissRequest: () -> Unit, modifier: Modifier = Modifier,
    content: @Composable () -> Unit) {
    val screen = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }

    BasicAlertDialog(onDismissRequest, modifier.widthIn(max = screen - frame.side * 2),
        DialogProperties(usePlatformDefaultWidth = false)) {
        NrDialogPane(frame.title, content = content)
    }
}

/** The surface of a dialog alone, for a dialog of the back stack, whose window the navigation opens. */
@Composable
fun NrDialogPane(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    NrSurface(NrSurfaceSpec(NrSurfaceRole.Raised, NrShape.hero),
        modifier.fillMaxWidth().semantics { paneTitle = title }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(NrSpace.xxl),
            verticalArrangement = Arrangement.spacedBy(NrSpace.lg)) {
            NrText(NrTextRole.Subhead, title)
            content()
        }
    }
}
