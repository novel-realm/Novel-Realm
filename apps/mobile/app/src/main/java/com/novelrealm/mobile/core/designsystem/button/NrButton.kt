// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.button

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgress
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

@Composable
fun NrButton(spec: NrButtonSpec, onClick: () -> Unit, modifier: Modifier = Modifier, owner: NrAppearance =
    materialAppearance()) {
    val target = modifier.busyDescription(spec.state)
    val enabled = spec.state == NrButtonStatus.Ready
    val content: @Composable RowScope.() -> Unit = {
        if (spec.state == NrButtonStatus.Loading) {
            NrProgress(Modifier.size(ButtonDefaults.IconSize), decorative = true, owner = owner)
            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
        } else if (spec.icon != null) {
            Icon(spec.icon, null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
        }

        Text(spec.label)
    }

    val palette = MaterialTheme.colorScheme.buttonPalette(spec.kind)
    val busy = spec.state == NrButtonStatus.Loading

    when (spec.kind) {
        NrButtonKind.Primary, NrButtonKind.Destructive -> Button(onClick, target, enabled,
            colors = ButtonDefaults.buttonColors(palette.fill, palette.label).keptWhile(busy), content = content)
        NrButtonKind.Secondary -> OutlinedButton(onClick, target, enabled,
            colors = ButtonDefaults.outlinedButtonColors(palette.fill, palette.label).keptWhile(busy),
            content = content)
        NrButtonKind.Tonal -> FilledTonalButton(onClick, target, enabled,
            colors = ButtonDefaults.filledTonalButtonColors(palette.fill, palette.label).keptWhile(busy),
            content = content)
        NrButtonKind.Text, NrButtonKind.DestructiveText -> TextButton(onClick, target, enabled,
            colors = ButtonDefaults.textButtonColors(palette.fill, palette.label).keptWhile(busy), content = content)
    }
}

// A pending action keeps its colours: greyed out like a refused one, it would read as unavailable while it runs.
private fun ButtonColors.keptWhile(busy: Boolean): ButtonColors =
    if (busy) copy(disabledContainerColor = containerColor, disabledContentColor = contentColor) else this

@Composable
fun NrIconButton(action: NrIconButtonSpec, onClick: () -> Unit, modifier: Modifier = Modifier, owner: NrAppearance =
    materialAppearance()) {
    val enabled = action.state == NrButtonStatus.Ready
    val target = modifier.busyDescription(action.state).semantics { contentDescription = action.description }
    val content: @Composable () -> Unit = {
        if (action.state == NrButtonStatus.Loading) NrProgress(Modifier.size(ButtonDefaults.IconSize),
            decorative = true, owner = owner)
        else Icon(action.icon, null,
            tint = if (action.highlighted) MaterialTheme.colorScheme.primary else LocalContentColor.current)
    }

    when {
        action.checked != null -> IconToggleButton(action.checked, { onClick() }, target, enabled, content = content)
        action.kind == NrIconKind.Tonal -> FilledTonalIconButton(onClick, target, enabled, content = content)
        action.kind == NrIconKind.Danger -> {
            val palette = MaterialTheme.colorScheme.dangerIconPalette()
            FilledIconButton(onClick, target, enabled,
                colors = IconButtonDefaults.filledIconButtonColors(palette.fill, palette.label), content = content)
        }
        else -> IconButton(onClick, target, enabled, content = content)
    }
}

@Composable
private fun Modifier.busyDescription(state: NrButtonStatus): Modifier {
    val busy = stringResource(R.string.kit_button_busy_state)

    return if (state == NrButtonStatus.Loading) semantics { stateDescription = busy } else this
}
