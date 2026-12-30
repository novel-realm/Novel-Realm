package com.novelrealm.mobile.core.designsystem.palette

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.gesture.compactTouchTarget
import com.novelrealm.mobile.core.designsystem.slider.NrSliderSpec
import com.novelrealm.mobile.core.designsystem.slider.rememberSliderState
import com.novelrealm.mobile.core.designsystem.slider.sliderTarget
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import kotlin.math.roundToInt

private val HEIGHT = 30.dp
private val BAR = 14.dp
private val KNOB = 26.dp
private val KNOB_EDGE = 3.dp
private val KNOB_SHADE = 5.dp
private const val KNOB_SHADE_ALPHA = 0.45f
private const val SIXTH = 60f
private const val LAST_HUE = 359.9f
private val HUES = List((NrHsv.FULL_HUE / SIXTH).toInt() + 1) { Color.hsv(it * SIXTH, 1f, 1f) }

/** The line of every hue, from left to right in every language, on the slider of the platform. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NrHueSlider(color: NrHsv, events: NrColorPickerEvents, modifier: Modifier = Modifier) {
    val degrees = color.hue.roundToInt()
    val spec = NrSliderSpec(stringResource(R.string.kit_color_hue_label),
        pluralStringResource(R.plurals.kit_color_hue_state, degrees, degrees), color.hue, 0f..LAST_HUE)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        // The native track starts half a thumb inside its bounds, and the line of the hues under the plane's own edges.
        Slider(rememberSliderState(spec), { events.onChange(color.copy(hue = it)) },
            modifier.padding(horizontal = NrSpace.xl - KNOB / 2).compactTouchTarget(HEIGHT).sliderTarget(spec),
            onValueChangeFinished = events.onSettle,
            thumb = { Box(Modifier.size(KNOB).drawBehind { drawPickerKnob(color.vivid, center) }) },
            track = { Box(Modifier.fillMaxWidth().height(BAR).drawBehind { drawHues() }) })
    }
}

private fun DrawScope.drawHues() {
    drawRoundRect(Brush.horizontalGradient(HUES), cornerRadius = CornerRadius(size.height / 2))
}

/** The knob of the plane and of the line of hues: the colour in a white ring, over a soft shade. */
internal fun DrawScope.drawPickerKnob(color: Color, at: Offset) {
    val radius = KNOB.toPx() / 2
    val shade = radius + KNOB_SHADE.toPx()

    drawCircle(Brush.radialGradient(radius / shade to NrPigment.black.copy(alpha = KNOB_SHADE_ALPHA),
        1f to NrPigment.transparent, center = at + Offset(0f, 1.dp.toPx()), radius = shade), shade,
        at + Offset(0f, 1.dp.toPx()))
    drawCircle(NrPigment.white, radius, at)
    drawCircle(color, radius - KNOB_EDGE.toPx(), at)
}
