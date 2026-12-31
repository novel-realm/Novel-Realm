package com.novelrealm.mobile.feature.reader.quote.selection

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.CustomAccessibilityAction
import com.novelrealm.mobile.R
import com.novelrealm.mobile.feature.reader.overlay.availableQuotes
import com.novelrealm.mobile.feature.reader.page.ReaderScreenState
import com.novelrealm.mobile.feature.reader.quote.highlight.ParagraphHighlight

// Compose rejects a node with 32 or more custom actions. Keep one place for the paragraph's comments.
private const val MAX_QUOTE_ACTIONS = 30

/**
 * What a paragraph of the chapter needs to take part in a selection: the highlight of the part selected, drawn with
 * the layout the page measures for it, and what accessibility offers: selecting the first sentence and opening its
 * quotes. The page knows where the paragraph is and handles its touches, so the paragraph reports nothing.
 */
internal class ParagraphSelection(
    val highlight: ParagraphHighlight,
    val lines: () -> List<IntRange>,
    val selectSentence: () -> Unit,
    val quoteActions: (onOpen: () -> Unit) -> List<CustomAccessibilityAction>,
)

@Composable
internal fun rememberParagraphSelection(screen: ReaderScreenState, index: Int): ParagraphSelection {
    val resources = LocalResources.current

    return remember(screen, index, resources) {
        val quote = screen.quote
        val paragraph = quote.layout.paragraphs[index]
        val length = quote.blocks[index].length
        val offsets by derivedStateOf {
            val card = quote.keptQuotes.card
            val range = if (card == null) quote.drawn else card.quote.range.takeUnless { card.fresh }

            range?.offsetsIn(index, length) ?: IntRange.EMPTY
        }

        val lines by derivedStateOf { quote.lines.offsets(index, length, offsets) }

        ParagraphSelection(
            lines = { lines },
            highlight = ParagraphHighlight(
                quote = quote,
                layout = { paragraph.textLayout },
                offsets = { offsets },
                origin = { quote.motion.origin?.minus(paragraph.bounds.topLeft) },
            ),
            selectSentence = { quote.selectFirstSentence(index) },
            quoteActions = { onOpen -> screen.quoteActions(index, resources, onOpen) },
        )
    }
}

/** Opens each quote of the paragraph [index], which can be deleted or covered after a screen reader listed it. */
private fun ReaderScreenState.quoteActions(index: Int, resources: Resources, onOpen: () -> Unit):
    List<CustomAccessibilityAction> =
    availableQuotes(index).take(MAX_QUOTE_ACTIONS).map { kept ->
        val label = resources.getString(R.string.reader_quote_open_action, kept.text)

        CustomAccessibilityAction(label) {
            val current = availableQuotes(index).find { it.id == kept.id }

            if (current != null) {
                onOpen()
                quote.openCard(current)
            }

            current != null
        }
    }
