package com.novelrealm.mobile.core.designsystem.menu

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.novelrealm.mobile.core.designsystem.elevation.NrElevation
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceRole
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens

private const val ENTRANCE_SCALE = 0.96f

internal val previewMenuSurface = NrSurfaceSpec(NrSurfaceRole.Raised, NrShape.tiny, NrElevation.menu)

/**
 * The card every menu of the kit sits on, the anchored one of a long press and the one under a lifted preview: raised,
 * growing in from [origin] as it fades in.
 */
@Composable
internal fun NrAppearance.NrMenuPanel(modifier: Modifier = Modifier, origin: TransformOrigin = TransformOrigin.Center,
    content: @Composable () -> Unit) {
    val motion = this.motion
    val progress = remember { Animatable(if (motion == NrMotion.Instant) 1f else 0f) }

    LaunchedEffect(motion) { progress.animateTo(1f, motion.effect()) }

    NrSurface(previewMenuSurface,
        modifier.padding(NrSpace.xs).graphicsLayer {
            alpha = progress.value
            transformOrigin = origin

            val scale = if (motion == NrMotion.Full) ENTRANCE_SCALE + (1f - ENTRANCE_SCALE) * progress.value else 1f
            scaleX = scale
            scaleY = scale
        }, content = content)
}

/** One action of a menu; [highlighted] marks the row under a finger that slides over the menu before it lifts. */
@Composable
internal fun NrMenuRow(action: NrMenuItemSpec, close: () -> Unit, modifier: Modifier = Modifier,
    highlighted: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val palette = if (action.destructive) MenuDefaults.itemColors(textColor = colors.error,
        leadingIconColor = colors.error) else MenuDefaults.itemColors()
    val row = if (highlighted) modifier.background(colors.onSurface.copy(alpha = NrSharedTokens.Opacity.pressed))
        else modifier

    val pick = {
        close()
        action.onClick()
    }

    val radio = action.enabled && !action.destructive && action.icon == null

    if (action.checked != null && radio) {
        RadioMenuItem(action.label, action.checked, pick, row)

        return
    }

    DropdownMenuItem(
        text = { NrText(action.labelRole, action.label, options = NrTextOptions(fontWeight = FontWeight.Normal)) },
        onClick = pick,
        enabled = action.enabled,
        colors = palette,
        modifier = row.semantics { action.checked?.let { selected = it } },
        leadingIcon = action.icon?.let { icon -> { Icon(icon, null) } },
        trailingIcon = if (action.checked == true) ({ Icon(Icons.Outlined.Check, null) }) else null,
    )
}
