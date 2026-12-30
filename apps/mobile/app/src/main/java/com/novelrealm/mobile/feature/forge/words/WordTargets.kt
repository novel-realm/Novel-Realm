package com.novelrealm.mobile.feature.forge.words

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Constraints
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.carddraw.press.CardPress
import com.novelrealm.mobile.core.carddraw.press.PlacedWord
import com.novelrealm.mobile.core.data.card.dressing.source
import com.novelrealm.mobile.core.data.card.dressing.worn
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.designsystem.keyboard.nrKeyboardTarget
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import com.novelrealm.mobile.feature.forge.edit.CardEdit
import com.novelrealm.mobile.feature.forge.edit.WordEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import kotlin.math.roundToInt

@Composable
internal fun WordTargets(state: ForgeUiState, onAction: (ForgeAction) -> Unit, modifier: Modifier = Modifier) {
    val card = state.stage.card ?: return
    val words = card.sheet.words
    val source = card.recipe.words.source(state.passage.original)
    val worn = card.recipe.words.worn(state.passage.original, card.recipe.look)
    val kept = card.recipe.words.kept ?: words.whole() ?: return

    Box(modifier.fillMaxSize().semantics { isTraversalGroup = true }, contentAlignment = AbsoluteAlignment.TopLeft) {
        words.forEach { word ->
            val on = if (state.view.shortening) word.range in kept
                else worn.any { it.start < word.range.end && it.end > word.range.start }

            Box(Modifier.over(word).semantics {
                // A drop cap is drawn separately from the rest of its word.
                contentDescription = source.substring(word.range.start, word.range.end)
                traversalIndex = word.range.start.toFloat()
                selected = on
            }.wordActions(word, state, onAction))
        }
    }
}

@Composable
private fun Modifier.wordActions(word: PlacedWord, state: ForgeUiState, onAction: (ForgeAction) -> Unit): Modifier {
    val mark = stringResource(R.string.forge_word_mark_action)
    val from = stringResource(R.string.forge_word_from_action)
    val until = stringResource(R.string.forge_word_until_action)
    val words = state.stage.card?.sheet?.words.orEmpty()
    val kept = state.recipe?.words?.kept ?: words.whole() ?: word.range

    fun act(edit: CardEdit): Boolean {
        onAction(ForgeAction.Edit(edit))

        return true
    }

    val ink = materialColors().accentInk

    if (state.view.shortening) {
        val start = CustomAccessibilityAction(from) {
            act(WordEdit.Keep(CardRange(word.range.start, maxOf(kept.end, word.range.end))))
        }

        val end = CustomAccessibilityAction(until) {
            act(WordEdit.Keep(CardRange(minOf(kept.start, word.range.start), word.range.end)))
        }

        return semantics { customActions = listOf(start, end) }.nrKeyboardTarget(ink) { key ->
            when (key) {
                Key.MoveHome -> start.action
                Key.MoveEnd -> end.action
                else -> null
            }
        }
    }

    val toggle = { act(WordEdit.Mark(word.range, state.view.pen)) }

    return semantics { onClick(mark, toggle) }.nrKeyboardTarget(ink) { key ->
        when (key) {
            Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter -> toggle
            else -> null
        }
    }
}

private fun List<PlacedWord>.whole(): CardRange? =
    if (isEmpty()) null else CardRange(first().range.start, last().range.end)

private operator fun CardRange.contains(range: CardRange): Boolean = range.start >= start && range.end <= end

/** Puts a target over [word], wherever the card has come. */
private fun Modifier.over(word: PlacedWord): Modifier = layout { measurable, constraints ->
    val unit = constraints.maxWidth / CardPress.WIDTH
    val box = word.box
    val size = Constraints.fixed((box.width * unit).roundToInt(), (box.height * unit).roundToInt())
    val target = measurable.measure(size)

    layout(target.width, target.height) { target.place((box.left * unit).roundToInt(), (box.top * unit).roundToInt()) }
}
