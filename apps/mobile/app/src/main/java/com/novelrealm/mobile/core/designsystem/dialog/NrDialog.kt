package com.novelrealm.mobile.core.designsystem.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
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
