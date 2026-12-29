package com.novelrealm.mobile.feature.reader.passage.text

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import com.novelrealm.mobile.R
import com.novelrealm.client.model.BlockActivityResponse
import com.novelrealm.mobile.core.designsystem.gesture.TouchExploration
import com.novelrealm.mobile.core.designsystem.keyboard.nrKeyboardTarget
import com.novelrealm.mobile.core.designsystem.keyboard.readWhenReady
import com.novelrealm.mobile.core.designsystem.motion.rememberEntrance
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.feature.reader.page.PageDisplay
import com.novelrealm.mobile.feature.reader.quote.highlight.quoteLines
import com.novelrealm.mobile.feature.reader.quote.selection.ParagraphSelection
import com.novelrealm.mobile.feature.reader.quote.selection.SelectableBlockText

private const val HIGHLIGHT_OPACITY = 0.20f

/** Below this opacity a fading highlight is no longer drawn. */
private const val VISIBLE_HIGHLIGHT_ALPHA = 0.01f

private val HighlightShape = NrShape.small

/**
 * Immutable so that a paragraph whose content did not change skips its recomposition: its selection is remembered per
 * paragraph and its activity is a value the reducers replace, never mutate.
 */
@Immutable
internal data class ParagraphContent(
    val index: Int,
    val text: String,
    val selection: ParagraphSelection,
    /** The opacity of its "go to passage" highlight, read while drawing; null when it is not highlighted. */
    val highlight: (() -> Float)?,
    val activity: BlockActivityResponse?,
)

/**
 * A paragraph with what sits below it: its marks, at its bottom right so that the text keeps the full width of the
 * page whether it was commented or not. Marks that arrive after the paragraph was drawn fade in rather than pop. The
 * quick bar and the picker float over the text, drawn by the panel, and the page handles the touches on the text.
 */
@Composable
internal fun ParagraphItem(
    paragraph: ParagraphContent,
    display: PageDisplay,
    reactions: ParagraphReactionsState,
    onOpenThread: () -> Unit,
) {
    val index = paragraph.index
    val marksArriveLate = remember { paragraph.activity == null }

    Column(modifier = Modifier.fillMaxWidth()) {
        ParagraphText(paragraph, display, onOpenThread)

        paragraph.activity?.let { activity ->
            val entrance = rememberEntrance(arriving = marksArriveLate, owner = display.style.appearance)

            Box(Modifier.graphicsLayer { alpha = entrance.value }) {
                ParagraphMarks(
                    activity = activity,
                    display = display,
                    onOpenReactions = { anchor -> reactions.openReactionBar(index, anchor, tally = true) },
                    onOpenThread = onOpenThread,
                )
            }
        }
    }
}

/** The text of the paragraph, with its "go to passage" highlight and the long press accessibility offers on it. */
@Composable
private fun ParagraphText(paragraph: ParagraphContent, display: PageDisplay, onOpenThread: () -> Unit) {
    val highlightColor = MaterialTheme.colorScheme.primary
    val openComments = stringResource(R.string.reader_passage_comments_description)
    val selectParagraph = stringResource(R.string.reader_paragraph_select_description)
    val labels = ParagraphLongPressLabels(openComments, selectParagraph)
    val highlight = paragraph.highlight?.let { alpha -> Modifier.passageHighlight(highlightColor, alpha) } ?: Modifier

    val lines = if (display.showInTextQuotes) Modifier.quoteLines(paragraph.selection, display.style.foreground)
        else Modifier

    SelectableBlockText(
        text = paragraph.text,
        selection = paragraph.selection,
        style = display.style,
        modifier = Modifier
            .fillMaxWidth()
            .then(highlight)
            .then(lines)
            .paragraphSemantics(display, paragraph, onOpenThread, labels),
    )
}

/**
 * A long press opens the comments of the paragraph, whose “Quote” action starts a quote. With the discussions hidden
 * from the text there are no comments to open, so it selects the paragraph to quote instead.
 */
private data class ParagraphLongPressLabels(val openComments: String, val selectParagraph: String)

@Composable
private fun Modifier.paragraphSemantics(display: PageDisplay, content: ParagraphContent,
    onOpenThread: () -> Unit, labels: ParagraphLongPressLabels): Modifier {
    val selection = content.selection
    val quote = selection.highlight.quote
    var origin by remember(selection) { mutableStateOf<FocusRequester?>(null) }

    val onOpen = { origin = FocusRequester() }

    content.OnFreshQuote(onOpen)

    val paragraph = origin?.let { focus -> readWhenReady(focus) { quote.keptQuotes.card == null } } ?: this

    val comments = display.showInTextComments
    val activate: () -> Boolean = {
        if (comments) onOpenThread() else selection.selectParagraph()
        true
    }

    return paragraph.semantics {
        if (display.showInTextQuotes) customActions = selection.quoteActions(onOpen)

        onLongClick(if (comments) labels.openComments else labels.selectParagraph, activate)
    }.nrKeyboardTarget(display.style.foreground) { key ->
        if (key == Key.Enter || key == Key.DirectionCenter) activate else null
    }
}

@Composable
private fun ParagraphContent.OnFreshQuote(onOpen: () -> Unit) {
    if (!TouchExploration.active(LocalContext.current)) return

    val card = selection.highlight.quote.keptQuotes.card

    if (card?.fresh == true && card.quote.range.start.block == index) SideEffect(card.quote.range, onOpen)
}

private fun Modifier.passageHighlight(color: Color, alpha: () -> Float) = drawBehind {
    val opacity = alpha()

    if (opacity > VISIBLE_HIGHLIGHT_ALPHA) {
        drawOutline(HighlightShape.createOutline(size, layoutDirection, this), color.copy(HIGHLIGHT_OPACITY * opacity))
    }
}
