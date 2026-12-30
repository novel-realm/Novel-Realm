package com.novelrealm.mobile.core.designsystem.palette

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import com.novelrealm.mobile.core.designsystem.tile.NrTileRow
import com.novelrealm.mobile.core.designsystem.tile.NrTileRowLayout
import com.novelrealm.mobile.core.designsystem.tile.NrTileRowSpec

private val HEIGHT = 43.dp
private val DOTS = NrTileRowLayout(NrSpace.md, PaddingValues(6.dp, 5.dp, NrSpace.lg, 5.dp))

/** The colours of a row: what they colour, the choices from the automatic one on, and the one worn. */
@Immutable
data class NrColorRowSpec<T>(val label: String, val choices: List<NrColorChoice<T>>, val chosen: T?)

/**
 * The colours something of the card can take: its first choice, then the way to any other colour, which [onPick] opens,
 * then the rest.
 */
@Composable
fun <T> NrColorRow(spec: NrColorRowSpec<T>, onChoose: (T) -> Unit, onPick: () -> Unit,
    modifier: Modifier = Modifier) {
    val picker = stringResource(R.string.kit_color_pick_description)
    val entries = remember(spec.choices) { spec.choices.take(1) + listOf(null) + spec.choices.drop(1) }

    val chosen = entries.indexOfFirst { it != null && it.id == spec.chosen }
    val row = DotRow(entries, chosen)

    LabelledDots(DotLabel(spec.label, 18.dp, 66.dp), row, modifier) { choice, place ->
        if (choice == null) PickerDot(picker, onPick, place)
        else ColorDot(choice, choice.id == spec.chosen, { onChoose(choice.id) }, place)
    }
}

/** The name of a row of colours: how far it stands from the edge and the least room it takes. */
@Immutable
internal data class DotLabel(val text: String, val start: Dp, val width: Dp)

/** Colours side by side and the place of the [chosen] one; a null entry is the way to any colour. */
@Immutable
internal data class DotRow<T>(val dots: List<NrColorChoice<T>?>, val chosen: Int)

/** A name, then colours that scroll. */
@Composable
internal fun <T> LabelledDots(label: DotLabel, colors: DotRow<T>, modifier: Modifier = Modifier,
    dot: @Composable (NrColorChoice<T>?, Modifier) -> Unit) {
    // The caller's ids are of any kind, and Android refuses a key that it cannot save: the place of a disc is its key.
    val row = remember(colors) { NrTileRowSpec(colors.dots.withIndex().toList(), { it.index }, DOTS, colors.chosen) }

    Row(modifier.fillMaxWidth().heightIn(min = HEIGHT), verticalAlignment = Alignment.CenterVertically) {
        NrText(NrTextRole.Secondary, label.text,
            Modifier.padding(start = label.start).widthIn(min = label.width).padding(end = NrSpace.sm),
            NrTextOptions(materialColors().inkMuted, maxLines = 1))
        NrTileRow(row, Modifier.weight(1f)) { (_, choice), place -> dot(choice, place) }
    }
}
