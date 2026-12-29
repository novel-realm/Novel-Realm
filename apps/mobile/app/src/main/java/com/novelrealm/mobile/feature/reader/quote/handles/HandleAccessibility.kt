package com.novelrealm.mobile.feature.reader.quote.handles

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.round
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.keyboard.nrKeyboardTarget
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteAction
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteBoundary
import com.novelrealm.mobile.feature.reader.quote.selection.QuotePosition
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteSelectionState
import java.text.BreakIterator

@Composable
internal fun HandleAccessibility(viewport: SelectionViewportState) {
    val range = viewport.quote.range ?: return
    val density = LocalDensity.current

    Box(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
        QuoteBoundary.entries.forEach { boundary ->
            val target = with(density) {
                viewport.handle(boundary)?.target(SelectionHandleDiameter.toPx() / 2, NrSize.touch.toPx() / 2,
                    viewport.bounds)
            }

            if (target != null) AccessibleHandle(boundary, target.topLeft, viewport.quote.wordSteps(range, boundary))
        }
    }
}

/** The moves of the end of [range] at [boundary] by one word, each under the arrow that asks for it. */
@Composable
private fun QuoteSelectionState.wordSteps(range: QuoteRange,
    boundary: QuoteBoundary): Map<Key, CustomAccessibilityAction> {
    val arrows = mapOf(Key.DirectionLeft to stringResource(R.string.reader_quote_previous_word_action),
        Key.DirectionRight to stringResource(R.string.reader_quote_next_word_action))

    return arrows.mapNotNull { (arrow, label) ->
        val moved = range.byWord(blocks, boundary, forward = arrow == Key.DirectionRight) ?: return@mapNotNull null

        arrow to CustomAccessibilityAction(label) {
            onAction(ChapterQuoteAction.Select(moved))
            true
        }
    }.toMap()
}

@Composable
private fun AccessibleHandle(boundary: QuoteBoundary, corner: Offset, steps: Map<Key, CustomAccessibilityAction>) {
    val description = stringResource(if (boundary == QuoteBoundary.START)
        R.string.reader_quote_selection_start_description else R.string.reader_quote_selection_end_description)
    Spacer(Modifier.absoluteOffset { corner.round() }.size(NrSize.touch).semantics {
        contentDescription = description
        customActions = steps.values.toList()
    }.nrKeyboardTarget(MaterialTheme.colorScheme.primary) { key -> steps[key]?.action })
}

/** Word selection must also work in languages that do not separate words with spaces. */
internal fun QuoteRange.byWord(blocks: List<String>, boundary: QuoteBoundary, forward: Boolean): QuoteRange? {
    val point = if (boundary == QuoteBoundary.START) start else end
    val indices = if (forward) point.block..blocks.lastIndex else point.block downTo 0

    for (index in indices) {
        val text = blocks[index]
        val positions = wordEdges(text, boundary)
        val offset = if (forward) positions.firstOrNull { index != point.block || it > point.offset }
        else positions.lastOrNull { index != point.block || it < point.offset }

        if (offset != null) return move(boundary, QuotePosition(index, offset), blocks).takeUnless { it == this }
    }

    return null
}

private fun wordEdges(text: String, boundary: QuoteBoundary): List<Int> = buildList {
    val iterator = BreakIterator.getWordInstance().apply { setText(text) }
    var start = iterator.first()
    var end = iterator.next()

    while (end != BreakIterator.DONE) {
        val word = text.substring(start, end).codePoints().anyMatch {
            Character.isLetterOrDigit(it) || Character.getType(it) == Character.OTHER_SYMBOL.toInt()
        }

        if (word) add(if (boundary == QuoteBoundary.START) start else end)
        start = end
        end = iterator.next()
    }
}
