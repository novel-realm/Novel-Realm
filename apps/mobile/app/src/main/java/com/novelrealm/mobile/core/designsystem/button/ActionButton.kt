// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.button

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.spacing.padding
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Opacity
import com.novelrealm.mobile.core.designsystem.theme.headerAction
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

@Composable
fun ActionButton(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(
        modifier = modifier,
        onClick = onClick,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
            )

            Text(
                text = title,
                textAlign = TextAlign.Center,
            )
        }
    }
}

data class HeaderActionSpec(val label: String, val icon: ImageVector, val tint: Color, val enabled: Boolean = true,
    val longClick: (() -> Unit)? = null, val longClickLabel: String? = null)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HeaderAction(action: HeaderActionSpec, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.minimumInteractiveComponentSize().clip(ButtonDefaults.textShape).combinedClickable(
        enabled = action.enabled, role = Role.Button, onClick = onClick, onLongClick = action.longClick,
        onLongClickLabel = action.longClickLabel), propagateMinConstraints = true) {
        Row(Modifier.defaultMinSize(ButtonDefaults.MinWidth, ButtonDefaults.MinHeight)
            .padding(ButtonDefaults.TextButtonContentPadding), horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(action.icon, null, Modifier.size(NrSize.iconInline), tint = action.tint)
                Spacer(Modifier.height(MaterialTheme.padding.extraSmall))
                Text(action.label, color = action.tint, style = MaterialTheme.typography.headerAction,
                    textAlign = TextAlign.Center)
            }
        }
    }
}

/** A labelled tool behaves as a switch when [checked] is set, and as a button otherwise. */
data class NrToolSpec(
    val label: String,
    val icon: ImageVector,
    val enabled: Boolean = true,
    val checked: Boolean? = null,
    val highlighted: Boolean = false,
)

@Composable
fun NrToolButton(tool: NrToolSpec, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = materialAppearance().colors
    val on = tool.checked == true
    val tint = if (on || tool.highlighted) colors.accentInk else colors.inkMuted
    val action = if (tool.checked == null) {
        Modifier.clickable(enabled = tool.enabled, role = Role.Button, onClick = onClick)
    } else {
        Modifier.toggleable(on, enabled = tool.enabled, role = Role.Switch) { onClick() }
    }

    Column(modifier.heightIn(min = NrSize.field).widthIn(min = NrSize.touch).clip(NrShape.medium)
        .then(action).alpha(if (tool.enabled) 1f else Opacity.disabledInk).padding(horizontal = NrSpace.xs),
        verticalArrangement = Arrangement.spacedBy(NrSpace.hair, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally) {
        NrIcon(NrIconSpec(tool.icon, null), Modifier.size(NrSize.iconAction), tint = tint)
        NrText(NrTextRole.Caption, tool.label, options = NrTextOptions(color = tint))
    }
}
