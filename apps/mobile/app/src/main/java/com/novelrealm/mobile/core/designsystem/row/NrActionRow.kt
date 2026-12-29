package com.novelrealm.mobile.core.designsystem.row

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextAlign
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.designsystem.surface.NrVerticalDivider
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

private enum class Spacing(val side: Dp, val gap: Dp) {
    Regular(NrSpace.sm, NrSpace.sm),
    Compact(NrSpace.hair, NrSpace.xs),
}

data class NrActionCell(
    val label: String,
    val color: Color,
    val onClick: () -> Unit,
    val icon: ImageVector? = null,
    val weight: Float = 1f,
)

/** A short panel can narrow the gaps on either side of a label before the actions have to stack. */
@Composable
fun NrActionRow(cells: List<NrActionCell>, modifier: Modifier = Modifier) {
    if (cells.isEmpty()) return

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val labels = labelWidths(cells)
        val room = maxWidth - NrLayout.hairline * cells.lastIndex
        val short = maxHeight < NrSize.touch * cells.size + NrSize.twoLineRow * 2
        val compact = cells.weighedByWidth(labels)

        when {
            cells.fitTheirWeights(labels, room) -> InlineCells(cells, Spacing.Regular)
            short && compact.totalWeight <= room.value -> InlineCells(compact, Spacing.Compact)
            else -> StackedCells(cells)
        }
    }
}

private val List<NrActionCell>.totalWeight get() = sumOf { it.weight.toDouble() }.toFloat()

private fun List<NrActionCell>.fitTheirWeights(labels: List<Dp>, room: Dp): Boolean {
    val unit = room / totalWeight

    return indices.all { unit * this[it].weight >= this[it].width(labels[it], Spacing.Regular) }
}

/** The same actions, each weighing the width it needs in dp once its gaps are narrowed. */
private fun List<NrActionCell>.weighedByWidth(labels: List<Dp>): List<NrActionCell> =
    mapIndexed { index, cell -> cell.copy(weight = cell.width(labels[index], Spacing.Compact).value) }

@Composable
private fun labelWidths(cells: List<NrActionCell>): List<Dp> {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge

    return cells.map { with(density) { measurer.measure(it.label, style).size.width.toDp() } }
}

private fun NrActionCell.width(label: Dp, spacing: Spacing): Dp {
    val glyph = if (icon == null) NrSpace.none else NrSize.iconCompact + spacing.gap

    return maxOf(NrSize.touch, label + glyph + spacing.side * 2)
}

@Composable
private fun StackedCells(cells: List<NrActionCell>) {
    Column {
        cells.forEachIndexed { index, cell ->
            if (index > 0) NrDivider()

            ActionCell(cell, Spacing.Regular, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun InlineCells(cells: List<NrActionCell>, spacing: Spacing) {
    Row {
        cells.forEachIndexed { index, cell ->
            if (index > 0) NrVerticalDivider(Modifier.height(NrSize.touch))

            ActionCell(cell, spacing, Modifier.weight(cell.weight))
        }
    }
}

@Composable
private fun ActionCell(cell: NrActionCell, spacing: Spacing, modifier: Modifier = Modifier) {
    Row(modifier.heightIn(min = NrSize.touch).clickable(role = Role.Button, onClick = cell.onClick)
        .padding(horizontal = spacing.side),
        horizontalArrangement = Arrangement.spacedBy(spacing.gap, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        cell.icon?.let { NrIcon(NrIconSpec(it, size = NrSize.iconCompact), tint = cell.color) }
        NrText(NrTextRole.Label, cell.label, options = NrTextOptions(color = cell.color, textAlign = TextAlign.Center))
    }
}
