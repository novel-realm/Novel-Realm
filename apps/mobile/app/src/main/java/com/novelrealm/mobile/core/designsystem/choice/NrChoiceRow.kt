package com.novelrealm.mobile.core.designsystem.choice

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.row.NrListRow
import com.novelrealm.mobile.core.designsystem.row.NrRowSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

data class NrChoiceRow(val label: String, val supporting: String? = null, val enabled: Boolean = true,
    val prominent: Boolean = false, val leading: (@Composable () -> Unit)? = null) {
    internal val markSize get() = if (prominent) NrSize.iconInline + NrSpace.hair else NrSize.iconInline
    internal val dotSize get() = if (prominent) NrSpace.md else NrSpace.sm

    internal fun row() = NrRowSpec(label, supporting, enabled = enabled, prominent = prominent,
        minHeight = if (prominent) NrSize.twoLineRow - NrSpace.xs else null)
}

@Composable
fun NrSwitchRow(row: NrChoiceRow, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) =
    materialAppearance().NrSwitchRow(row, checked, onChange, modifier)

@Composable
fun NrAppearance.NrSwitchRow(row: NrChoiceRow, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier =
    Modifier) {
    val appearance = this

    val haptics = rememberNrHaptics()
    appearance.NrListRow(row.row(), modifier.toggleable(checked, row.enabled, Role.Switch) {
        haptics.tick()
        onChange(it)
    }, leading = row.leading, trailing = { appearance.SwitchMark(checked, row.enabled) })
}

@Composable
fun NrCheckRow(row: NrChoiceRow, state: ToggleableState, onToggle: () -> Unit, modifier: Modifier = Modifier) =
    materialAppearance().NrCheckRow(row, state, onToggle, modifier)

@Composable
fun NrAppearance.NrCheckRow(row: NrChoiceRow, state: ToggleableState, onToggle: () -> Unit, modifier: Modifier =
    Modifier) {
    val appearance = this

    val haptics = rememberNrHaptics()
    appearance.NrListRow(row.row(), modifier.triStateToggleable(state, row.enabled, Role.Checkbox) {
        haptics.tick()
        onToggle()
    }, leading = row.leading, trailing = { appearance.ChoiceMark(row, state, radio = false) })
}

@Composable
fun NrRadioRow(row: NrChoiceRow, selected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier) =
    materialAppearance().NrRadioRow(row, selected, onSelect, modifier)

@Composable
fun NrAppearance.NrRadioRow(row: NrChoiceRow, selected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier) {
    val appearance = this

    val haptics = rememberNrHaptics()
    appearance.NrListRow(row.row(), modifier.selectable(selected, row.enabled, Role.RadioButton) {
        if (!selected) {
            haptics.tick()
            onSelect()
        }
    }, leading = row.leading, trailing = {
        appearance.ChoiceMark(row, ToggleableState(selected), radio = true)
    })
}

@Composable
private fun NrAppearance.SwitchMark(checked: Boolean, enabled: Boolean) {
    val appearance = this

    val colors = appearance.colors
    val scheme = MaterialTheme.colorScheme
    val active = checked && enabled
    val fill by animateColorAsState(if (active) colors.accentFill else scheme.surfaceVariant,
        appearance.motion.effect(Duration.fast), label = "switch track")
    val position by animateFloatAsState(if (checked) 1f else 0f, appearance.motion.controlSpring(),
        label = "switch thumb")

    appearance.SwitchTrack(active, position, fill)
}

@Composable
private fun NrAppearance.SwitchTrack(active: Boolean, position: Float, fill: androidx.compose.ui.graphics.Color) {
    val colors = this.colors
    val scheme = MaterialTheme.colorScheme
    Canvas(Modifier.size(width = NrSize.touch, height = NrSize.iconAction + NrSpace.xs)) {
        val edge = size.height / 2
        val radius = CornerRadius(edge)
        drawRoundRect(fill, cornerRadius = radius)

        if (!active) {
            drawRoundRect(scheme.outline, cornerRadius = radius, style = Stroke(NrLayout.hairline.toPx()))
        }

        val fraction = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Ltr) position else 1f - position
        drawCircle(if (active) colors.onAccentFill else scheme.outline, edge - NrSpace.xs.toPx(),
            Offset(edge + (size.width - 2 * edge) * fraction, edge))
    }
}

@Composable
private fun NrAppearance.ChoiceMark(row: NrChoiceRow, state: ToggleableState, radio: Boolean) {
    val appearance = this

    val colors = MaterialTheme.colorScheme
    val checked = state != ToggleableState.Off
    val shape = if (radio) NrShape.circle else NrShape.tiny
    val active = checked && row.enabled
    val ink = if (active) colors.primary else colors.outline
    val fill by animateColorAsState(if (active && !radio) colors.primary else colors.surface,
        appearance.motion.effect(Duration.fast), label = "choice fill")

    Box(Modifier.size(row.markSize).background(fill, shape).border(NrLayout.focusStroke, ink, shape),
        contentAlignment = Alignment.Center) {
        if (checked && radio) Box(Modifier.size(row.dotSize).background(ink, NrShape.circle))
        else if (checked) appearance.CheckIcon(state, active)
    }
}


@Composable
private fun NrAppearance.CheckIcon(state: ToggleableState, active: Boolean) {
    val appearance = this

    val colors = appearance.colors
    val icon = if (state == ToggleableState.Indeterminate) Icons.Outlined.Remove else Icons.Outlined.Check
    val mark = when {
        !active -> colors.inkMuted
        appearance.dark -> colors.onAccentFill
        else -> colors.onMedia
    }

    Icon(icon, null, Modifier.size(NrSize.iconMeta), tint = mark)
}
