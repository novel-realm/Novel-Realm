package com.novelrealm.mobile.feature.forge.panel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.designsystem.choice.NrChoice
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceGroup
import com.novelrealm.mobile.core.designsystem.slider.NrSliderSpec
import com.novelrealm.mobile.core.designsystem.slider.NrToolSlider
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.toolpanel.NrToolSegments
import com.novelrealm.mobile.feature.forge.edit.CardLevel
import com.novelrealm.mobile.feature.forge.edit.LookEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState

/** Larger letters than this one leave no room for two sliders on a line. */
private const val PAIRED_SCALE = 1.15f

private val CardLevel.label: Int get() = when (this) {
    CardLevel.DIM -> R.string.forge_level_dim_label
    CardLevel.BLUR -> R.string.forge_level_blur_label
    CardLevel.SPLIT -> R.string.forge_level_split_label
    CardLevel.MATTER, CardLevel.MARKER -> R.string.forge_level_strength_label
    CardLevel.SIZE -> R.string.forge_level_size_label
}

/** The rows of a page that go together: its colours, its sliders and its segments. */
@Composable
internal fun ToolRows(modifier: Modifier = Modifier, rows: @Composable () -> Unit) {
    Column(modifier, Arrangement.spacedBy(NrSpace.hair)) { rows() }
}

/** The few places or ways a card can choose from, side by side. */
@Composable
internal fun <T> SegmentRow(choices: List<T>, chosen: T, label: (T) -> Int, onChoose: (T) -> Unit) {
    val group = NrChoiceGroup(choices.map { NrChoice(it, stringResource(label(it))) }, chosen)

    NrToolSegments(group, onChoose, Modifier.padding(horizontal = NrSpace.lg))
}

/** The slider of a [level], the card following it until the finger leaves. */
@Composable
internal fun LevelRow(level: CardLevel, state: ForgeUiState, onAction: (ForgeAction) -> Unit,
    modifier: Modifier = Modifier) {
    val look = state.recipe?.look ?: return

    LevelSlider(level, level.spec(look, state.live), onAction, modifier)
}

/** Two levels that go together, on one line while the letters leave their sliders the room. */
@Composable
internal fun LevelPair(levels: Pair<CardLevel, CardLevel>, state: ForgeUiState, onAction: (ForgeAction) -> Unit) {
    val look = state.recipe?.look ?: return

    if (LocalDensity.current.fontScale > PAIRED_SCALE) {
        LevelRow(levels.first, state, onAction)
        LevelRow(levels.second, state, onAction)
    } else Row {
        levels.toList().forEach { level ->
            LevelSlider(level, level.spec(look, state.live).copy(paired = true), onAction, Modifier.weight(1f))
        }
    }
}

@Composable
private fun LevelSlider(level: CardLevel, spec: NrSliderSpec, onAction: (ForgeAction) -> Unit,
    modifier: Modifier = Modifier) {
    NrToolSlider(spec, { onAction(ForgeAction.Preview(LookEdit.Level(level, it))) }, modifier) {
        onAction(ForgeAction.Settle)
    }
}

@Composable
private fun CardLevel.spec(look: CardLook, live: (() -> ForgeUiState)?): NrSliderSpec {
    val preview by remember(live, this) {
        derivedStateOf { (live?.invoke()?.preview as? LookEdit.Level)?.takeIf { it.target == this } }
    }

    val current = preview?.let { set(look, it.value) } ?: look
    val value = percent(current)?.let { stringResource(R.string.forge_level_percent_label, it) }

    return NrSliderSpec(stringResource(label), value ?: stringResource(R.string.forge_auto_label), knob(current), range)
}
