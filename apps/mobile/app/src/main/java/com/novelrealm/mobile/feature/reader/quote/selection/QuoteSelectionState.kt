package com.novelrealm.mobile.feature.reader.quote.selection

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteAction
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteUiState
import com.novelrealm.mobile.feature.reader.quote.creation.QuoteChapter
import com.novelrealm.mobile.feature.reader.quote.highlight.ChapterQuoteLines
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.motion.QuoteMotion
import com.novelrealm.mobile.feature.reader.quote.sentence.ChapterSentences
import com.novelrealm.mobile.feature.reader.quote.sentence.SentenceDrag
import kotlinx.coroutines.flow.StateFlow

@Stable
class QuoteSelectionState(
    val blocks: List<String>,
    state: State<ChapterQuoteUiState>,
    language: String = "",
    val onAction: (ChapterQuoteAction) -> Unit,
) {
    val uiState by state
    val keptQuotes by derivedStateOf { uiState.keptQuotes }
    internal val lines = ChapterQuoteLines { keptQuotes }
    internal val layout = ChapterTextLayout(blocks.size)
    private val sentences = ChapterSentences(blocks, language)
    internal val range by derivedStateOf { uiState.selection?.takeIf { it.fits(blocks) } }
    val active by derivedStateOf { range != null }
    internal val motion = QuoteMotion()

    internal var shown by mutableStateOf<QuoteRange?>(null)

    internal val drawn: QuoteRange? get() = range ?: shown

    val presented by derivedStateOf { active || shown != null }

    internal var sentenceDrag by mutableStateOf<SentenceDrag?>(null)

    internal fun sentenceAt(block: Int, local: Offset): QuoteRange? =
        layout.characterAt(block, local)?.let { sentences.at(block, it) }

    internal fun beginSentence(block: Int, local: Offset): SentenceDrag? {
        val first = sentenceAt(block, local) ?: return null
        val origin = layout.paragraphs[block].bounds.topLeft + local
        val drag = SentenceDrag(this, first, origin - Offset(0f, layout.shift))
        sentenceDrag = drag
        motion.origin = origin
        onAction(ChapterQuoteAction.Select(first))

        return drag
    }

    internal fun selectFirstSentence(index: Int) {
        val sentence = sentences.at(index, 0) ?: return
        motion.origin = null
        onAction(ChapterQuoteAction.Select(sentence))
    }

    fun selectParagraph(index: Int) {
        val text = blocks.getOrNull(index)?.takeIf { it.isNotBlank() } ?: return
        motion.origin = null
        onAction(ChapterQuoteAction.Select(QuoteRange.inBlock(index, 0, text.length)))
    }

    internal fun move(boundary: QuoteBoundary, root: Offset, origin: QuotePosition): QuoteRange? {
        val point = layout.positionAt(root)?.let { hit ->
            val extending = if (boundary == QuoteBoundary.START) hit < origin else hit > origin

            if (extending) layout.wordEdge(hit, boundary) else hit
        }

        val moved = point?.let { range?.move(boundary, it, blocks) }
        moved?.let { onAction(ChapterQuoteAction.Select(it)) }

        return moved
    }

    fun clear() = onAction(ChapterQuoteAction.Cancel)

    fun openCard(quote: KeptQuote) = onAction(ChapterQuoteAction.OpenCard(quote))

    fun closeCard() = onAction(ChapterQuoteAction.CloseCard)

    fun leaveCard() = onAction(ChapterQuoteAction.LeaveCard)
}

@Composable
internal fun rememberQuoteSelectionState(
    chapter: QuoteChapter,
    uiState: StateFlow<ChapterQuoteUiState>,
    onAction: (ChapterQuoteAction) -> Unit,
): QuoteSelectionState {
    val state = key(uiState) { uiState.collectAsStateWithLifecycle() }

    return remember(chapter, state, onAction) {
        QuoteSelectionState(chapter.blocks, state, chapter.language, onAction)
    }
}
