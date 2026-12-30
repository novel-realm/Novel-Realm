package com.novelrealm.mobile.core.designsystem.palette

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.keyboard.nrFocusRing
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import kotlin.math.roundToInt

private const val KEY_STEP = 0.04f
private const val SPOKEN_STEP = 0.1f
private const val PERCENT = 100

/**
 * Every shade of a hue: more vivid towards the right, darker towards the bottom, in every language, as a spectrum has
 * no reading direction. The knob follows the finger, an arrow key moves it by a step, and a screen reader has an action
 * for each way.
 */
@Composable
internal fun NrColorPlane(color: NrHsv, events: NrColorPickerEvents, modifier: Modifier = Modifier) {
    val current by rememberUpdatedState(color)
    val latest by rememberUpdatedState(events)
    val move = { saturation: Float, value: Float ->
        latest.onChange(current.copy(saturation = saturation.coerceIn(0f, 1f), value = value.coerceIn(0f, 1f)))
    }

    val step = { right: Float, up: Float ->
        move(current.saturation + right, current.value + up)
        latest.onSettle()
    }

    Box(modifier.fillMaxWidth().nrFocusRing(materialColors().ink).planeSemantics(color, step)
        .onKeyEvent { event -> event.direction()?.let { step(it.x * KEY_STEP, it.y * KEY_STEP) } != null }
        .focusable().pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                move(down.position.x / size.width, 1f - down.position.y / size.height)
                down.consume()
                drag(down.id) {
                    move(it.position.x / size.width, 1f - it.position.y / size.height)
                    it.consume()
                }

                latest.onSettle()
            }
        }.drawWithContent {
            drawContent()
            drawPickerKnob(color.color, Offset(color.saturation * size.width, (1f - color.value) * size.height))
        }.clip(NrShape.medium).drawBehind {
            drawRect(Brush.horizontalGradient(listOf(NrPigment.white, color.vivid)))
            drawRect(Brush.verticalGradient(listOf(NrPigment.transparent, NrPigment.black)))
        })
}

@Composable
private fun Modifier.planeSemantics(color: NrHsv, step: (Float, Float) -> Unit): Modifier {
    val label = stringResource(R.string.kit_color_shade_label)
    val state = stringResource(R.string.kit_color_shade_state, (color.saturation * PERCENT).roundToInt(),
        (color.value * PERCENT).roundToInt())
    val ways = listOf(
        stringResource(R.string.kit_color_vivid_action) to Offset(SPOKEN_STEP, 0f),
        stringResource(R.string.kit_color_pale_action) to Offset(-SPOKEN_STEP, 0f),
        stringResource(R.string.kit_color_light_action) to Offset(0f, SPOKEN_STEP),
        stringResource(R.string.kit_color_dark_action) to Offset(0f, -SPOKEN_STEP),
    )

    return semantics {
        contentDescription = label
        stateDescription = state
        customActions = ways.map { (name, way) ->
            CustomAccessibilityAction(name) {
                step(way.x, way.y)

                true
            }
        }
    }
}

/** The way an arrow key moves the knob, null for any other key. */
private fun KeyEvent.direction(): Offset? {
    if (type != KeyEventType.KeyDown) return null

    return when (key) {
        Key.DirectionRight -> Offset(1f, 0f)
        Key.DirectionLeft -> Offset(-1f, 0f)
        Key.DirectionUp -> Offset(0f, 1f)
        Key.DirectionDown -> Offset(0f, -1f)
        else -> null
    }
}
