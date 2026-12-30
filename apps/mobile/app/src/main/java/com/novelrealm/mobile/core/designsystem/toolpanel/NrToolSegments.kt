package com.novelrealm.mobile.core.designsystem.toolpanel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import com.novelrealm.mobile.core.designsystem.chip.NrTogglePill
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceGroup
import com.novelrealm.mobile.core.designsystem.editor.NrEditorGeometry
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.label.rememberFittedLabel
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.segment

/** One of a few places or sides, in a rounded line cut into equal parts. */
@Composable
fun <T> NrToolSegments(group: NrChoiceGroup<T>, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberNrHaptics()
    val parts = group.options.map { NrTogglePill(it.label, it.id == group.selected) }

    SegmentBar(parts, modifier.selectableGroup()) { index ->
        Modifier.selectable(parts[index].on, role = Role.RadioButton) {
            if (!parts[index].on) {
                haptics.tick()
                onSelect(group.options[index].id)
            }
        }
    }
}

/** Settings that go together and are each on or off, in the same rounded line as [NrToolSegments]. */
@Composable
fun NrToolSwitches(parts: List<NrTogglePill>, onToggle: (Int) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberNrHaptics()

    SegmentBar(parts, modifier) { index ->
        Modifier.toggleable(parts[index].on, role = Role.Switch) {
            haptics.tick()
            onToggle(index)
        }
    }
}

/** Equal parts between hairlines; a label too long for its part shrinks with the others rather than being cut. */
@Composable
private fun SegmentBar(parts: List<NrTogglePill>, modifier: Modifier = Modifier, touch: @Composable (Int) -> Modifier) {
    if (parts.isEmpty()) return

    val line = MaterialTheme.colorScheme.outline

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val style = rememberFittedLabel(parts.map { it.label }, maxWidth / parts.size - NrSpace.md,
            MaterialTheme.typography.segment)

        Row(Modifier.height(IntrinsicSize.Min).clip(NrShape.pill).border(NrLayout.hairline, line, NrShape.pill)) {
            parts.forEachIndexed { index, part ->
                if (index > 0) Box(Modifier.width(NrLayout.hairline).fillMaxHeight().background(line))

                Segment(part, style, touch(index).weight(1f))
            }
        }
    }
}

@Composable
private fun Segment(part: NrTogglePill, style: TextStyle, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme

    Box((if (part.on) Modifier.background(scheme.secondaryContainer) else Modifier).then(modifier)
        .heightIn(min = NrEditorGeometry.toolRow), Alignment.Center) {
        NrText(NrTextRole.Inherit, part.label, options = NrTextOptions(
            if (part.on) scheme.onSecondaryContainer else scheme.onSurfaceVariant, maxLines = 1, style = style))
    }
}
