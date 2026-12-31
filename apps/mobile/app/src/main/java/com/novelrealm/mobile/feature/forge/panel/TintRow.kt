package com.novelrealm.mobile.feature.forge.panel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.carddraw.ground.tone
import com.novelrealm.mobile.core.carddraw.press.CardPalette
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.designsystem.palette.NrColorChoice
import com.novelrealm.mobile.core.designsystem.palette.NrColorPicker
import com.novelrealm.mobile.core.designsystem.palette.NrColorPickerEvents
import com.novelrealm.mobile.core.designsystem.palette.NrColorPickerSpec
import com.novelrealm.mobile.core.designsystem.palette.NrColorRow
import com.novelrealm.mobile.core.designsystem.palette.NrColorRowSpec
import com.novelrealm.mobile.core.designsystem.palette.NrHsv
import com.novelrealm.mobile.feature.forge.edit.CardTint
import com.novelrealm.mobile.feature.forge.edit.LookEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.press.PressedCard
import com.novelrealm.mobile.feature.forge.view.ForgeLayer

private const val RECENT = 3
private const val RGB = 0xFFFFFF

private val PressedCard.palette: CardPalette get() = pictures.colors(recipe.look.ground)

private val CardTint.label: Int get() = when (this) {
    CardTint.GROUND -> R.string.forge_tint_ground_label
    CardTint.LETTERS -> R.string.forge_tint_letters_label
    CardTint.MARK, CardTint.DECOR, CardTint.FRAME -> R.string.forge_color_label
}

private val CardTint.title: Int get() = when (this) {
    CardTint.GROUND -> R.string.forge_picker_ground_title
    CardTint.LETTERS -> R.string.forge_picker_letters_title
    CardTint.MARK -> R.string.forge_picker_mark_title
    CardTint.DECOR -> R.string.forge_picker_decor_title
    CardTint.FRAME -> R.string.forge_picker_frame_title
}

/** The colours of a [tint]: the one the card finds, the last picked, those of the novel, then fixed ones. */
@Composable
internal fun TintRow(tint: CardTint, state: ForgeUiState, onAction: (ForgeAction) -> Unit,
    modifier: Modifier = Modifier) {
    val look = state.recipe?.look ?: return
    val card = state.stage.card ?: return
    val palette = card.palette
    val worn = tint.of(look)
    val recent = state.shelf.recent
    val last = (listOf(worn).filter { it.picked && it !in tint.choices && it !in recent } + recent).take(RECENT)
    val auto = NrColorChoice(CardColor.AUTO.value, stringResource(R.string.forge_auto_label), Color(palette.key),
        Color(palette.pale))
    val dots = (last + (tint.choices - last.toSet())).mapNotNull { color ->
        palette.tone(color)?.let { NrColorChoice(color.value, color.name(color == last.firstOrNull()), Color(it)) }
    }

    NrColorRow(NrColorRowSpec(stringResource(tint.label), listOf(auto) + dots, worn.value),
        { onAction(ForgeAction.Edit(LookEdit.Tint(tint, CardColor(it)))) },
        {
            val seen = NrHsv.of(Color(tint.seen(card.sheet.colors, state.view.pen)))

            onAction(ForgeAction.Show(state.view.copy(layer = ForgeLayer.Picker(tint, seen))))
        }, modifier)
}

/** Any colour, for what the row it was opened from sets. */
@Composable
internal fun TintPicker(picker: ForgeLayer.Picker, state: ForgeUiState, onAction: (ForgeAction) -> Unit,
    modifier: Modifier = Modifier) {
    val palette = state.stage.card?.palette
    val recent = state.shelf.recent.mapNotNull { palette?.tone(it) }.map { Color(it) }

    NrColorPicker(NrColorPickerSpec(stringResource(picker.target.title), picker.color, recent), NrColorPickerEvents(
        onChange = {
            onAction(ForgeAction.Show(state.view.copy(layer = picker.copy(color = it, touched = true))))
            onAction(ForgeAction.Preview(LookEdit.Tint(picker.target, it.color.picked(), fromPicker = true)))
        },
        onSettle = { onAction(ForgeAction.Settle) },
        onBack = { onAction(ForgeAction.Show(state.view.copy(layer = null))) },
    ), modifier)
}

@Composable
@ReadOnlyComposable
private fun CardColor.name(last: Boolean): String = when (this) {
    CardColor.KEY -> stringResource(R.string.forge_color_key_description)
    CardColor.SECOND -> stringResource(R.string.forge_color_second_description)
    CardColor.MID -> stringResource(R.string.forge_color_mid_description)
    CardColor.DEEP -> stringResource(R.string.forge_color_deep_description)
    CardColor.PALE -> stringResource(R.string.forge_color_pale_description)
    CardColor.LIGHT -> stringResource(R.string.forge_color_light_description)
    CardColor.DARK -> stringResource(R.string.forge_color_dark_description)
    CardColor.PAPER -> stringResource(R.string.forge_color_paper_description)
    CardColor.CHALK -> stringResource(R.string.forge_color_chalk_description)
    CardColor.SLATE -> stringResource(R.string.forge_color_slate_description)
    CardColor.NIGHT -> stringResource(R.string.forge_color_night_description)
    else -> if (last) stringResource(R.string.forge_color_last_description) else value
}

private fun Color.picked(): CardColor = CardColor("#%06X".format(toArgb() and RGB))
