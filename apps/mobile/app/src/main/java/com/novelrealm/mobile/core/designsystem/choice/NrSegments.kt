package com.novelrealm.mobile.core.designsystem.choice

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

@Composable
fun <T> NrSegments(group: NrChoiceGroup<T>, onSelect: (T) -> Unit, modifier: Modifier = Modifier,
    owner: NrAppearance = materialAppearance()) {
    if (group.options.isEmpty()) return

    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val widest = group.options.maxOf { measurer.measure(it.label, it.labelStyle(style)).size.width }
    val minimum = with(LocalDensity.current) { widest.toDp() } + NrSpace.lg

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val surface = Modifier.fillMaxWidth().clip(NrShape.medium).background(colors.surfaceVariant).selectableGroup()

        if (minimum * group.options.size + NrSpace.sm > maxWidth) {
            Column(surface) {
                group.options.forEach {
                    owner.NrRadioRow(NrChoiceRow(it.label, enabled = it.enabled),
                        it.id == group.selected, { onSelect(it.id) })
                }
            }
        } else {
            owner.SegmentedTrack(group, onSelect, surface)
        }
    }
}

@Composable
private fun <T> NrAppearance.SegmentedTrack(group: NrChoiceGroup<T>, onSelect: (T) -> Unit, modifier: Modifier =
    Modifier) {
    val colors = MaterialTheme.colorScheme
    val index = group.options.indexOfFirst { it.id == group.selected }
    val position by animateFloatAsState(index.coerceAtLeast(0).toFloat(),
        this@SegmentedTrack.motion.selectionSpring(), label = "segment position")
    val track = modifier.padding(NrSpace.xs).drawBehind {
        if (index >= 0) {
            val gap = NrSpace.hair.toPx()
            val cell = (size.width - gap * (group.options.size - 1)) / group.options.size
            val logical = position * (cell + gap)
            val x = if (layoutDirection == LayoutDirection.Ltr) logical else size.width - cell - logical
            drawRoundRect(colors.surfaceContainerHigh, Offset(x, 0f), Size(cell, size.height),
                CornerRadius(NrSpace.sm.toPx()))
        }
    }

    Row(track, horizontalArrangement = Arrangement.spacedBy(NrSpace.hair)) {
        group.options.forEach { option ->
            Segment(option, option.id == group.selected, { onSelect(option.id) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun <T> Segment(choice: NrChoice<T>, selected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberNrHaptics()

    Box(modifier.clip(NrShape.small).selectable(selected, choice.enabled, Role.RadioButton) {
        if (!selected) {
            haptics.tick()
            onSelect()
        }
    }.heightIn(min = NrSize.touch).padding(NrSpace.xs), contentAlignment = Alignment.Center) {
        Text(choice.label, style = choice.labelStyle(MaterialTheme.typography.labelLarge),
            textAlign = TextAlign.Center,
            color = if (selected) colors.primary else colors.onSurfaceVariant)
    }
}

private fun NrChoice<*>.labelStyle(base: TextStyle) =
    if (fontFamily == null) base else base.copy(fontFamily = fontFamily)
