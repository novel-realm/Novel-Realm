package com.novelrealm.mobile.feature.reader.passage.text

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.haptics.NrHaptics
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.spacing.NrReadingGeometry
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionCount
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionTarget
import com.novelrealm.mobile.core.ui.emoji.reaction.ReactionAnchor
import com.novelrealm.mobile.feature.reader.page.PageDisplay
import com.novelrealm.mobile.feature.reader.page.ReaderScreenState
import com.novelrealm.mobile.feature.reader.page.paragraphAt
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialAction
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialViewModel
import com.novelrealm.mobile.feature.reader.quote.selection.rememberParagraphSelection
import kotlin.math.roundToInt
import kotlinx.coroutines.withTimeoutOrNull

private const val HIGHLIGHT_FADE_MILLIS = 600

/** Half a line of text: the quick bar opened by a double tap leaves the touched line readable. */
private val TouchedLineHalfHeight = NrReadingGeometry.touchedLineHalfHeight

/**
 * The paragraphs of the chapter, with the reactions and comments of their passages, for the list of the page to lay
 * out: [list] receives the gestures of the page and the paragraph of each index. A paragraph catches no touch itself:
 * the list hit-tests its paragraphs once for all of them.
 */
@Composable
internal fun ChapterTextPanel(
    screen: ReaderScreenState,
    display: PageDisplay,
    viewModel: PassageSocialViewModel = viewModel(
        key = passagesKey(screen.chapterId),
        factory = PassageSocialViewModel.factory(screen.chapterId),
    ),
    list: @Composable (gestures: Modifier, paragraph: @Composable (Int) -> Unit) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val uiState = state.withPendingRemovals()
    val reactions = rememberParagraphReactionsState(display.showInTextReactions)
    val haptic = rememberNrHaptics()
    val highlightedBlock = screen.focus.highlightedBlock
    val highlightAlpha = animateFloatAsState(
        targetValue = if (highlightedBlock >= 0) 1f else 0f,
        animationSpec = tween(durationMillis = HIGHLIGHT_FADE_MILLIS),
        label = "highlightAlpha",
    )

    // The fade is read where the highlight is drawn, so that it redraws one paragraph instead of recomposing them all.
    val highlight = remember(highlightAlpha) { { highlightAlpha.value } }
    val openThread = remember(viewModel) { { index: Int -> viewModel.onAction(PassageSocialAction.OpenThread(index)) } }
    val touches = PageTouches(screen, display, reactions, haptic, openThread)
    val gestures = Modifier.pointerInput(touches) {
        val warmAfter = viewConfiguration.longPressTimeoutMillis / 2

        detectTapGestures(
            // A press held halfway to a long press lays its paragraph out then, out of the frame of the selection.
            onPress = { position ->
                if (withTimeoutOrNull(warmAfter) { tryAwaitRelease() } == null) touches.warm(position)
            },
            onTap = { touches.tap() },
            onDoubleTap = if (display.showInTextReactions) { position -> touches.doubleTap(position, this) } else null,
            onLongPress = touches::longPress,
        )
    }

    Box(Modifier.fillMaxSize()) {
        list(gestures) { index ->
            ParagraphItem(
                paragraph = ParagraphContent(
                    index = index,
                    text = screen.blocks[index],
                    selection = rememberParagraphSelection(screen.quote, index),
                    highlight = highlight.takeIf { index == highlightedBlock },
                    activity = uiState.activity[index],
                ),
                display = display,
                reactions = reactions,
                onOpenThread = { openThread(index) },
            )
        }

        display.style.appearance.ParagraphReactionOverlays(screen.palette, reactions) { index ->
            val activity = uiState.activity[index]

            ReactionTarget(
                reactions = activity?.reactions.orEmpty().map { tally ->
                    ReactionCount(tally.emoji, tally.count, tally.emoji in activity?.myReactions.orEmpty())
                },
                onPick = { emoji -> viewModel.onAction(PassageSocialAction.ReactToBlock(index, emoji)) },
            )
        }
    }
}

/**
 * The touches of the page. A tap shows or hides the bars, or ends a selection. On the text of a paragraph, a double
 * tap opens the quick bar over the touched line; the bar is a popup that takes the next tap, so closing it never
 * toggles the bars. A long press opens the discussion of the paragraph; without the discussions in the text, it
 * selects the word under the finger instead, since no discussion is there to quote from.
 */
private data class PageTouches(
    val screen: ReaderScreenState,
    val display: PageDisplay,
    val reactions: ParagraphReactionsState,
    val haptic: NrHaptics,
    val openThread: (Int) -> Unit,
) {
    fun tap() {
        if (screen.quote.active) screen.quote.clear() else screen.chrome.toggleBars()
    }

    fun doubleTap(position: Offset, density: Density) {
        val index = screen.page.paragraphAt(position)?.first
        val window = screen.page.coordinates?.takeIf { it.isAttached }?.localToWindow(position)

        if (index != null && window != null) {
            haptic.tick()
            reactions.openReactionBar(index, touchAnchor(window, density))
        }
    }

    /** Lays out the paragraph under [position] ahead of a long press, which then finds its layout ready. */
    fun warm(position: Offset) {
        screen.page.paragraphAt(position)
    }

    fun longPress(position: Offset) {
        val (index, local) = screen.page.paragraphAt(position) ?: return

        if (display.showInTextComments) {
            haptic.longPress()
            openThread(index)
        } else if (screen.quote.selectWord(index, local)) {
            haptic.longPress()
        }
    }
}

private fun touchAnchor(point: Offset, density: Density): ReactionAnchor {
    val halfLine = with(density) { TouchedLineHalfHeight.roundToPx() }

    return ReactionAnchor(point.x.roundToInt(), point.y.roundToInt(), halfLine)
}

/** The key of the passages of a chapter: its text, its end and its thread sheet share one ViewModel. */
internal fun passagesKey(chapterId: Long): String = "passages-$chapterId"
