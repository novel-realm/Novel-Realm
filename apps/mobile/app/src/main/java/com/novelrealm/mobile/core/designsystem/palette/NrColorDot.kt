package com.novelrealm.mobile.core.designsystem.palette

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import com.novelrealm.mobile.core.designsystem.tile.chosenRing
import com.novelrealm.mobile.core.designsystem.tile.innerHairline

private val DOT = 34.dp
private val RING_GAP = 2.5.dp
private const val EDGE_ALPHA = 0.18f
private const val HALF = 0.5f

/**
 * From three o'clock, where a sweep starts, to ten o'clock, where the violet of the wheel stands under a red at noon. A
 * wheel that starts at noon shows its seam there: the column of pixels on the axis takes the opposite hue.
 */
private const val VIOLET = -150f
private const val HEART_ALPHA = 0.62f
private val HEART = 11.dp
private val PLUS = 7.dp
private val STROKE = 2.5.dp

/**
 * A colour one can choose, known to its caller by [id] and to a screen reader by [name]. A [second] colour splits the
 * disc along its diagonal: the choice that lets the card find the colour by itself.
 */
@Immutable
data class NrColorChoice<T>(val id: T, val name: String, val color: Color, val second: Color? = null)

@Composable
internal fun <T> ColorDot(choice: NrColorChoice<T>, chosen: Boolean, onChoose: () -> Unit,
    modifier: Modifier = Modifier) {
    val colors = materialColors()
    val haptics = rememberNrHaptics()

    Box(modifier.chosenRing(if (chosen) colors.accentInk else Color.Transparent, DOT / 2, RING_GAP)
        .size(DOT).clip(NrShape.circle).selectable(chosen, role = Role.RadioButton) {
            if (!chosen) {
                haptics.tick()
                onChoose()
            }
        }.semantics { contentDescription = choice.name }.splitFill(choice.color, choice.second ?: choice.color)
        .innerHairline(if (chosen) Color.Transparent else colors.onMedia.copy(alpha = EDGE_ALPHA), DOT / 2))
}

/** The disc that opens the free picker: every hue around a plus. */
@Composable
internal fun PickerDot(description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = materialColors()

    Box(modifier.size(DOT).clip(NrShape.circle).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description }.drawWithCache {
            val hues = Brush.sweepGradient(NrPigment.rainbow)

            onDrawBehind {
                rotate(VIOLET) { drawRect(hues) }
                drawCircle(colors.canvas.copy(alpha = HEART_ALPHA), HEART.toPx())
                listOf(Offset(PLUS.toPx(), 0f), Offset(0f, PLUS.toPx())).forEach { arm ->
                    drawLine(colors.onMedia, center - arm, center + arm, STROKE.toPx())
                }
            }
        })
}

private fun Modifier.splitFill(first: Color, second: Color): Modifier = drawWithCache {
    val brush = Brush.linearGradient(HALF to first, HALF to second, start = Offset.Zero,
        end = Offset(size.width, size.height))

    onDrawBehind { drawRect(brush) }
}
