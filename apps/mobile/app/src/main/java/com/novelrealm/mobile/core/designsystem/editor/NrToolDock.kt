package com.novelrealm.mobile.core.designsystem.editor

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.label.rememberFittedLabel
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.theme.toolName

private val PILL = DpSize(60.dp, 32.dp)

/**
 * The tools of an editor in one row, each an icon over its name. A pill slides to the [selected] tool.
 * The names shrink together when one would not fit its place.
 */
@Composable
fun NrToolDock(items: List<NrToolItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val motion = materialAppearance().motion

    BoxWithConstraints(modifier) {
        val slot = maxWidth / items.size
        val names = rememberFittedLabel(items.map { it.name }, slot - NrSpace.xs, MaterialTheme.typography.toolName)
        val pillX = animateDpAsState(slot * selected + (slot - PILL.width) / 2, motion.controlSpring(),
            label = "dock pill")

        Box(Modifier.offset { IntOffset(pillX.value.roundToPx(), 0) }
            .size(PILL).background(scheme.secondaryContainer, NrShape.pill))
        Row(Modifier.selectableGroup()) {
            items.forEachIndexed { index, item ->
                Tool(item, index == selected, names, Modifier.weight(1f).heightIn(min = NrSize.field)
                    .selectable(index == selected, role = Role.Tab) { onSelect(index) })
            }
        }
    }
}

@Composable
private fun Tool(item: NrToolItem, open: Boolean, style: TextStyle, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme

    Column(modifier, Arrangement.spacedBy(NrSpace.xs), Alignment.CenterHorizontally) {
        Box(Modifier.size(PILL), Alignment.Center) {
            NrIcon(NrIconSpec(item.icon),
                tint = if (open) scheme.onSecondaryContainer else scheme.onSurfaceVariant)
        }

        NrText(NrTextRole.Inherit, item.name, options = NrTextOptions(
            if (open) scheme.onSurface else scheme.onSurfaceVariant, maxLines = 1,
            fontWeight = if (open) FontWeight.Bold else null, style = style))
    }
}

/** A tool of a [NrToolDock]: its name and its icon. */
@Immutable
data class NrToolItem(val name: String, val icon: ImageVector)
