package com.novelrealm.mobile.core.designsystem.actionpill

import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import com.novelrealm.mobile.core.designsystem.elevation.NrElevation
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceRole
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Opacity

/**
 * A thin pill of named actions, laid over a page beside what they act on. A name always shows whole: in a narrow room
 * the names go under their icons, then each action takes its own line. [note] says below why an action is refused.
 */
@Composable
fun NrActionPill(actions: List<NrPillItem>, modifier: Modifier = Modifier, note: (@Composable () -> Unit)? = null) {
    if (actions.isEmpty()) return

    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val names = actions.map { measurer.measure(it.label, style).size.width }

    BoxWithConstraints(modifier) {
        val fit = LocalDensity.current.fitPill(names, constraints.maxWidth)

        NrSurface(NrSurfaceSpec(NrSurfaceRole.Raised, NrShape.large, NrElevation.bar, outlined = true)) {
            Column(Modifier.width(IntrinsicSize.Max)) {
                PillActions(actions, fit)
                note?.let {
                    NrDivider()
                    it()
                }
            }
        }
    }
}

/** An action of a [NrActionPill]; [highlighted] gives its icon and its name the accent colour. */
data class NrPillItem(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val highlighted: Boolean = false,
)

@Composable
private fun PillActions(actions: List<NrPillItem>, fit: PillFit) {
    val inset = Modifier.padding(PillInset)

    if (fit.arrangement == PillArrangement.Listed) {
        Column(inset) {
            actions.forEach { PillButton(it, fit, Modifier.fillMaxWidth()) }
        }
    } else {
        Row(inset) {
            actions.forEach { PillButton(it, fit) }
        }
    }
}

// A press shows on a shape lower than the target, which leaves the inset around it once more.
@Composable
private fun PillButton(item: NrPillItem, fit: PillFit, modifier: Modifier = Modifier) {
    val press = remember { MutableInteractionSource() }
    val side = with(LocalDensity.current) { fit.side.toDp() }
    val alignment = if (fit.arrangement == PillArrangement.Listed) Alignment.CenterStart else Alignment.Center

    Box(
        modifier
            .clickable(press, indication = null, enabled = item.enabled, role = Role.Button, onClick = item.onClick)
            .sizeIn(minWidth = NrSize.touch, minHeight = NrSize.touch)
            .padding(vertical = PillInset),
        propagateMinConstraints = true,
    ) {
        CompositionLocalProvider(LocalContentColor provides item.ink()) {
            Box(
                Modifier
                    .clip(NrShape.medium)
                    .indication(press, ripple())
                    .padding(horizontal = side, vertical = NrSpace.xs),
                contentAlignment = alignment,
            ) {
                PillLabel(item, fit.arrangement)
            }
        }
    }
}

@Composable
@ReadOnlyComposable
private fun NrPillItem.ink(): Color {
    val colors = MaterialTheme.colorScheme

    return when {
        !enabled -> colors.onSurface.copy(alpha = Opacity.disabledInk)
        highlighted -> colors.primary
        else -> colors.onSurface
    }
}

@Composable
private fun PillLabel(item: NrPillItem, arrangement: PillArrangement) {
    val icon = NrIconSpec(item.icon, size = PillIconSize)
    val style = MaterialTheme.typography.labelLarge

    if (arrangement == PillArrangement.Under) {
        Column(verticalArrangement = Arrangement.spacedBy(NrSpace.hair),
            horizontalAlignment = Alignment.CenterHorizontally) {
            NrIcon(icon)
            Text(item.label, style = style)
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(PillIconGap), verticalAlignment = Alignment.CenterVertically) {
            NrIcon(icon)
            Text(item.label, style = style)
        }
    }
}
