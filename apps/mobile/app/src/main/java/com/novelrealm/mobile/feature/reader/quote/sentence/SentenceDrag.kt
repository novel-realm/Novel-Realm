package com.novelrealm.mobile.feature.reader.quote.sentence

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import com.novelrealm.mobile.core.designsystem.haptics.NrHaptics
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteAction
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteSelectionState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The first sentence stays fixed even when the finger crosses it or the page scrolls under it. */
internal class SentenceDrag(private val quote: QuoteSelectionState, private val first: QuoteRange, root: Offset) {
    var finger by mutableStateOf(root)
        private set
    private var last = first

    fun extend(root: Offset = finger) {
        finger = root

        val point = root + Offset(0f, quote.layout.shift)
        val block = quote.layout.nearestParagraph(point.y) ?: return
        val local = point - quote.layout.paragraphs[block].bounds.topLeft
        val target = quote.sentenceAt(block, local) ?: return
        val range = QuoteRange(minOf(first.start, target.start), maxOf(first.end, target.end))

        if (range != last) {
            last = range
            quote.onAction(ChapterQuoteAction.Select(range))
        }
    }
}

/** The page and the selection overlay receive touches in different coordinates. Both follow the finger in the root. */
internal fun Modifier.sentenceGesture(quote: QuoteSelectionState, haptic: NrHaptics,
    paragraphAt: (Offset) -> Pair<Int, Offset>?): Modifier = pointerInput(quote) {
    coroutineScope {
        val warmAfter = viewConfiguration.longPressTimeoutMillis / 2

        awaitEachGesture {
            val down = awaitFirstDown()
            val warm = launch {
                delay(warmAfter)
                paragraphAt(down.position)?.let { (block, local) -> quote.sentenceAt(block, local) }
            }

            val held = awaitLongPressOrCancellation(down.id)
            warm.cancel()

            if (held != null) {
                val (block, local) = paragraphAt(held.position) ?: return@awaitEachGesture
                val drag = quote.beginSentence(block, local) ?: return@awaitEachGesture

                haptic.longPress()

                try {
                    follow(held, drag)
                } finally {
                    quote.sentenceDrag = null
                }
            }
        }
    }
}

private suspend fun AwaitPointerEventScope.follow(held: PointerInputChange, drag: SentenceDrag) {
    val origin = drag.finger - held.position

    held.consume()

    do {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull { it.id == held.id } ?: break
        change.consume()

        if (change.pressed) drag.extend(origin + change.position)
    } while (change.pressed)
}
