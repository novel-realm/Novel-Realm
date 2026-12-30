package com.novelrealm.mobile.core.designsystem.slider

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.gesture.compactTouchTarget
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialColors

private val HEIGHT = 34.dp
private val PAIRED_HEIGHT = 24.dp
private val LABEL = 78.dp
private val VALUE = 44.dp
private val START = 18.dp
private const val STACKED_SCALE = 1.4f

/**
 * A setting of an editor on one line: its name, a slider, and its value on the right. With a large text, or when two
 * of them share the line, the slider goes below them. [onSettle] says that the finger or the key has left, which makes
 * one step of a whole slide.
 */
@Composable
fun NrToolSlider(spec: NrSliderSpec, onChange: (Float) -> Unit, modifier: Modifier = Modifier,
    onSettle: () -> Unit = {}) {
    val slide = Modifier.compactTouchTarget(if (spec.paired) PAIRED_HEIGHT else HEIGHT)
    val target = modifier.fillMaxWidth().heightIn(min = HEIGHT)

    if (spec.paired || LocalDensity.current.fontScale > STACKED_SCALE) {
        Column(target.padding(START, NrSpace.none, NrSpace.lg, NrSpace.none)) {
            Row {
                SliderName(spec.label)
                Spacer(Modifier.weight(1f))
                SliderValue(spec.valueLabel)
            }

            NrSlider(spec, onChange, slide, onSettle)
        }
    } else {
        // The native track starts half a thumb inside its bounds, and the one drawn here starts at the bounds.
        Row(target.padding(START, NrSpace.none, NrSpace.lg, NrSpace.none),
            Arrangement.spacedBy(NrSpace.md - NrSliderThumb / 2), Alignment.CenterVertically) {
            SliderName(spec.label, Modifier.widthIn(min = LABEL))
            NrSlider(spec, onChange, slide.weight(1f), onSettle)
            SliderValue(spec.valueLabel, Modifier.widthIn(min = VALUE))
        }
    }
}

@Composable
private fun SliderName(name: String, modifier: Modifier = Modifier) = NrText(NrTextRole.Secondary, name,
    modifier.clearAndSetSemantics {}, NrTextOptions(materialColors().inkMuted, maxLines = 1))

@Composable
private fun SliderValue(value: String, modifier: Modifier = Modifier) = NrText(NrTextRole.PostMeta, value,
    modifier.clearAndSetSemantics {}, NrTextOptions(materialColors().inkMuted, maxLines = 1,
        textAlign = TextAlign.End))
