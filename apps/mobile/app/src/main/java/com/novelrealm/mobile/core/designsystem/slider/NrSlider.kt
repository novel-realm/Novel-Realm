package com.novelrealm.mobile.core.designsystem.slider

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

internal val NrSliderThumb = NrSpace.lg

/**
 * The native slider handles keyboard steps, RTL dragging and the accessibility set-progress action. [onSettle] says
 * that the finger or the key has left.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NrSlider(
    spec: NrSliderSpec,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onSettle: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val accent = if (spec.enabled) colors.primary else colors.outline
    val fraction = ((spec.value - spec.range.start) / (spec.range.endInclusive - spec.range.start)).coerceIn(0f, 1f)

    Slider(
        state = rememberSliderState(spec), onValueChange = onChange, enabled = spec.enabled,
        onValueChangeFinished = onSettle,
        modifier = modifier.sliderTarget(spec),
        thumb = { Box(Modifier.size(NrSliderThumb).background(accent, NrShape.circle)) },
        track = {
            Box(Modifier.fillMaxWidth().height(NrSpace.xs).clip(NrShape.pill).background(colors.outlineVariant)) {
                Box(Modifier.fillMaxWidth(fraction).height(NrSpace.xs).background(accent))
            }
        },
    )
}

/** The value stays the caller's: the slider reports a drag through onValueChange and shows what comes back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberSliderState(spec: NrSliderSpec): SliderState {
    val state = remember(spec.steps, spec.range) { SliderState(steps = spec.steps, trackRange = spec.range) }
    state.value = spec.value

    return state
}

/** What a slider says to a screen reader, on a target as tall as a finger. */
internal fun Modifier.sliderTarget(spec: NrSliderSpec): Modifier = semantics(mergeDescendants = true) {
    contentDescription = spec.label
    stateDescription = spec.valueLabel
}.fillMaxWidth().height(NrSize.touch)

/** Playback and reading positions have a continuous 0..1 range and a live value supplied by the page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NrSeekBar(label: String, fraction: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val state = remember { SliderState() }
    state.value = fraction.coerceIn(0f, 1f)

    Slider(state, onChange, modifier.semantics { contentDescription = label })
}
