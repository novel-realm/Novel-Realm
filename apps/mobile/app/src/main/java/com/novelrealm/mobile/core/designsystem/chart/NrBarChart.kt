package com.novelrealm.mobile.core.designsystem.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

private val ChartHeight = 140.dp
private val BarRadius = 4.dp
private const val BAR_FILL = 0.62f
private const val RESTING_ALPHA = 0.55f

/**
 * One bar: its [label] under the axis, empty beside a label wider than its bar, and the [description] said when it is
 * tapped or read.
 */
data class NrBar(val label: String, val value: Long, val description: String)

/**
 * Vertical bars with rounded tops, scaled to the highest. A tap on a bar raises it and says its [NrBar.description]
 * above the chart; [summary] is what a screen reader says of the whole chart.
 */
@Composable
fun NrBarChart(bars: List<NrBar>, summary: String, modifier: Modifier = Modifier) {
    var picked by rememberSaveable(bars.size) { mutableStateOf<Int?>(null) }
    val paint = BarPaint(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.surfaceContainerHighest)

    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = summary },
        verticalArrangement = Arrangement.spacedBy(NrSpace.xs)) {
        NrText(NrTextRole.Meta, picked?.let { bars.getOrNull(it)?.description } ?: " ")
        Canvas(Modifier.fillMaxWidth().height(ChartHeight).barTaps(bars) { index ->
            picked = if (picked == index) null else index
        }) {
            drawBars(bars, picked, paint)
        }

        Row(Modifier.fillMaxWidth()) {
            bars.forEach { bar ->
                Text(bar.label, Modifier.weight(1f).wrapContentWidth(unbounded = true),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    softWrap = false, maxLines = 1)
            }
        }
    }
}

/** The colour of the bars, and that of the track each one stands on. */
private data class BarPaint(val bar: Color, val track: Color)

/** Hands [onTap] the index of the bar under a tap, each bar owning an equal slot of the width. */
private fun Modifier.barTaps(bars: List<NrBar>, onTap: (Int) -> Unit): Modifier = pointerInput(bars) {
    detectTapGestures { offset ->
        onTap((offset.x / (size.width.toFloat() / bars.size)).toInt().coerceIn(bars.indices))
    }
}

/** Draws [bars] scaled to the highest, the [picked] one at full colour and the others resting while one is picked. */
private fun DrawScope.drawBars(bars: List<NrBar>, picked: Int?, paint: BarPaint) {
    val highest = bars.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: 1
    val slot = size.width / bars.size
    val width = slot * BAR_FILL
    val radius = CornerRadius(BarRadius.toPx())

    bars.forEachIndexed { index, bar ->
        val left = slot * index + (slot - width) / 2
        val height = size.height * bar.value / highest
        val alpha = if (picked == null || picked == index) 1f else RESTING_ALPHA

        drawRoundRect(paint.track, Offset(left, size.height - 2.dp.toPx()), Size(width, 2.dp.toPx()), radius)

        if (bar.value > 0) {
            val top = RoundRect(left, size.height - height, left + width, size.height, radius, radius)
            drawPath(Path().apply { addRoundRect(top) }, paint.bar.copy(alpha = alpha))
        }
    }
}
