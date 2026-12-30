package com.novelrealm.mobile.core.designsystem.palette

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.gesture.compactTouchTarget
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

private val GAP = 9.dp
private val PLANE = 138.dp
private val PLANE_OVER_RECENT = 88.dp

/** What the picker colours, the colour under the finger, and those picked last, the newest first. */
@Immutable
data class NrColorPickerSpec(val title: String, val color: NrHsv, val recent: List<Color> = emptyList())

/** [onChange] follows the finger, [onSettle] says it has left, [onBack] returns to the row of colours. */
@Immutable
data class NrColorPickerEvents(val onChange: (NrHsv) -> Unit, val onSettle: () -> Unit, val onBack: () -> Unit)

/** The free choice of a colour: a plane for its shade, a line for its hue, and the colours picked last. */
@Composable
fun NrColorPicker(spec: NrColorPickerSpec, events: NrColorPickerEvents, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(GAP)) {
        PickerTitle(spec.title, events.onBack)
        NrColorPlane(spec.color, events, Modifier.padding(horizontal = NrSpace.xl)
            .height(if (spec.recent.isEmpty()) PLANE else PLANE_OVER_RECENT))
        NrHueSlider(spec.color, events)

        if (spec.recent.isNotEmpty()) RecentColors(spec, events)
    }
}

@Composable
private fun PickerTitle(title: String, onBack: () -> Unit) {
    Row(Modifier.padding(start = NrSpace.xs).compactTouchTarget(NrSize.iconState),
        verticalAlignment = Alignment.CenterVertically) {
        NrIconButton(NrIconButtonSpec(stringResource(R.string.kit_color_back_description),
            Icons.AutoMirrored.Filled.ArrowBack), onBack)
        NrText(NrTextRole.Section, title, Modifier.padding(start = NrSpace.hair))
    }
}

@Composable
private fun RecentColors(spec: NrColorPickerSpec, events: NrColorPickerEvents) {
    val label = DotLabel(stringResource(R.string.kit_color_recent_label), 20.dp, 78.dp)
    val resources = LocalResources.current
    val dots = remember(spec.recent, resources) {
        spec.recent.mapIndexed { index, color ->
            NrColorChoice(index, resources.getString(R.string.kit_color_recent_description, index + 1), color)
        }
    }

    val current = spec.color.color

    LabelledDots(label, DotRow(dots, dots.indexOfFirst { it.color == current })) { choice, place ->
        if (choice != null) {
            ColorDot(choice, choice.color == current, {
                events.onChange(NrHsv.of(choice.color))
                events.onSettle()
            }, place)
        }
    }
}
