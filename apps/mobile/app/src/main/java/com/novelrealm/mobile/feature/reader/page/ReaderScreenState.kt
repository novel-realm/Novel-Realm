package com.novelrealm.mobile.feature.reader.page

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.core.ui.readertext.TextAnchor
import com.novelrealm.mobile.feature.reader.chapter.NO_COMMENT
import com.novelrealm.mobile.feature.reader.passage.text.NO_BLOCK
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuotes
import com.novelrealm.mobile.feature.reader.quote.kept.OpenQuoteCard
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteSelectionState
import com.novelrealm.mobile.feature.reader.swipe.ChapterSwipeState
import com.novelrealm.mobile.feature.reader.swipe.rememberChapterSwipeState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** The chapter id the chapter panels are keyed by before the first chapter is loaded. */
const val NO_CHAPTER_ID = 0L

const val UNMEASURED_PERCENT = -1

private const val FULL_PERCENT = 100

private const val HIGHLIGHT_MILLIS = 2600L

/**
 * The bars of the reader, its settings sheet, the drawer of the member's quotes, and the panels that cover the page.
 * The bars start hidden, as Mihon's menu does: they lay over the top of the text, which a chapter opens on.
 */
@Stable
class ReaderChromeState(barsVisible: Boolean = false, settingsOpen: Boolean = false, quotesOpen: Boolean = false) {

    var barsVisible by mutableStateOf(barsVisible)
        private set

    var settingsOpen by mutableStateOf(settingsOpen)
        private set

    var quotesOpen by mutableStateOf(quotesOpen)
        private set

    private var coveringPanels by mutableIntStateOf(0)

    /** Whether a panel covers the page: its own gestures win over the chapter swipe, and the system bars stay. */
    val pageCovered: Boolean
        get() = settingsOpen || quotesOpen || coveringPanels > 0

    fun showBars() {
        barsVisible = true
    }

    fun hideBars() {
        barsVisible = false
    }

    fun toggleSettings() {
        settingsOpen = !settingsOpen
    }

    fun closeSettings() {
        settingsOpen = false
    }

    /** Opens the drawer over the page alone, without the bars it was asked from. */
    fun openQuotes() {
        hideBars()
        quotesOpen = true
    }

    fun closeQuotes() {
        quotesOpen = false
    }

    fun cover() {
        coveringPanels += 1
    }

    fun uncover() {
        coveringPanels = (coveringPanels - 1).coerceAtLeast(0)
    }

    companion object {
        val Saver: Saver<ReaderChromeState, Any> = listSaver(
            save = { listOf(it.barsVisible, it.settingsOpen, it.quotesOpen) },
            restore = { ReaderChromeState(it[0], it[1], it[2]) },
        )
    }
}

@Composable
fun rememberReaderChromeState(): ReaderChromeState =
    rememberSaveable(saver = ReaderChromeState.Saver) { ReaderChromeState() }

/**
 * A panel of the chapter covers the page while it is open. A GIF picker does not: it lies over the composer that
 * opened it, which already does.
 */
@Composable
fun CoverPageEffect(covering: Boolean, chrome: ReaderChromeState) {
    DisposableEffect(covering, chrome) {
        if (covering) chrome.cover()
        onDispose { if (covering) chrome.uncover() }
    }
}

/**
 * What the reader came for, as a quote or a notification names it: the passage at [requestedBlock], or
 * [discussionComment], a comment to show in the discussion under the chapter.
 */
@Stable
class PassageFocus(val requestedBlock: Int = NO_BLOCK, val discussionComment: Long = NO_COMMENT) {

    var highlightedBlock by mutableIntStateOf(NO_BLOCK)
        private set

    /** Tints the paragraph at [index] for a moment, or until [cardOpen]: a card marks its own sentence. */
    suspend fun highlight(index: Int, cardOpen: () -> Boolean) {
        highlightedBlock = index
        withTimeoutOrNull(HIGHLIGHT_MILLIS) { snapshotFlow(cardOpen).first { it } }
        highlightedBlock = NO_BLOCK
    }
}

/** The first line on screen before a change of the type of the page, null for its top, and the type it was in. */
internal data class Reflow(val anchor: TextAnchor?, val type: PageType?)

/**
 * The state of the reader's interface for one chapter: the [blocks] of its text, the chrome, the list of the page, the
 * swipe and the passage in focus.
 */
@Stable
class ReaderScreenState internal constructor(
    val keys: ChapterKeys,
    val quote: QuoteSelectionState,
    val chrome: ReaderChromeState,
    val page: ChapterList,
    val swipe: ChapterSwipeState,
    val focus: PassageFocus,
) {
    var palette by mutableStateOf(ReactionPalette())
        internal set

    val blocks: List<String> get() = quote.blocks

    val keptQuotes: KeptQuotes get() = quote.keptQuotes
    val quoteCard: OpenQuoteCard? get() = keptQuotes.card
    internal var quoteCardHeight by mutableIntStateOf(0)
    internal val visibleCardHeight get() = if (quoteCard == null) 0 else quoteCardHeight

    /** The id the comments and reactions of the chapter go by; [NO_CHAPTER_ID] while the server gives it none. */
    val chapterId: Long get() = keys.chapterId

    /** The chapter on the page, which its list and the position it records go by. */
    val pageKey: Long get() = keys.page

    /** Whether the page took its place once, and where it was left: it keeps its place across a rotation. */
    internal val visit: ReaderPageVisit get() = page.visit

    var discussionTop by mutableIntStateOf(0)

    /**
     * Whether the discussion under the chapter came near the screen, which composes it at the end of the list: the
     * comments are asked for then, as most readings never reach them.
     */
    val discussionNear: Boolean get() = discussionTop > 0

    /** The first line on screen before the type changed, kept on screen in the type that follows. */
    internal var beforeReflow: Reflow? = null

    /**
     * Whether the page took its opening place, which its first composition gives it. The page keeps it, so that the
     * screen made again when the community of the chapter arrives leaves the page where the member reads.
     */
    internal var placed: Boolean
        get() = page.placed
        set(value) {
            page.placed = value
        }

    var lastReadingPercent by mutableIntStateOf(UNMEASURED_PERCENT)
        private set

    /** Where the member last read, recorded with [lastReadingPercent]: the position the reader keeps. */
    var lastReadingPosition by mutableStateOf<ChapterPosition?>(null)
        private set

    /** The reading percentage, or [UNMEASURED_PERCENT] until the page is laid out. */
    val percent: Int get() = page.percent

    private val inDiscussion: Boolean by derivedStateOf { page.discussionShown(discussionTop) }

    init {
        quote.layout.geometry = page
    }

    internal fun chapterPercent(saved: Int): Int =
        if (inDiscussion) lastReadingPercent.takeUnless { it == UNMEASURED_PERCENT } ?: saved else percent

    /**
     * Follows the reading percentage as the page moves, by a finger, by a seek or by an accessibility service: a move
     * that lands in the discussion, or starts past the end of the text, leaves the position where the text was left.
     */
    internal fun recordReading(previous: Int, current: Int, position: ChapterPosition) {
        if (chrome.pageCovered || quote.active) return

        progressFromScroll(previous, current, inDiscussion)?.let {
            lastReadingPercent = it
            lastReadingPosition = position
            visit.moved = true
        }
    }

    /**
     * Records a chapter that shows whole as read when it opens at [opening], as Mihon does one of a single page: the
     * member has nothing to scroll.
     */
    internal fun recordWhole(opening: PageOpening, position: ChapterPosition) {
        val fromText = opening == PageOpening.Top || opening is PageOpening.Saved

        if (!fromText || !page.whole) return

        lastReadingPercent = FULL_PERCENT
        lastReadingPosition = position
    }

    suspend fun seek(fraction: Float) {
        val (index, offset) = page.target(page.anchorAt((fraction.coerceIn(0f, 1f) * FULL_PERCENT).toInt()))

        page.state.scrollToItem(index, offset)
    }

    /** Brings the paragraph at [block] on screen, just under the top bar, [topInset] pixels high. */
    internal suspend fun showPassage(block: Int, topInset: Int) =
        page.state.scrollToItem(page.item(block), page.gapAbove(block) - topInset)

    /** The block to quote, or `null` when the index lies outside the chapter. */
    fun quotedBlock(index: Int): Int? = index.takeIf { it in blocks.indices }
}

/**
 * The reading percentage a move from [previous] to [current] records: none when it starts past the end of the text or
 * lands in the discussion, which a fling can reach without the reader having read the end.
 */
internal fun progressFromScroll(previous: Int, current: Int, inDiscussion: Boolean): Int? =
    current.takeIf { previous != UNMEASURED_PERCENT && previous < FULL_PERCENT && it != UNMEASURED_PERCENT &&
        !inDiscussion }

/**
 * The page survives changes to the community id in [keys] and to the palette of the open picker.
 */
@Composable
fun rememberReaderScreenState(
    keys: ChapterKeys, quote: QuoteSelectionState, focus: PassageFocus, palette: ReactionPalette,
): ReaderScreenState {
    val chrome = rememberReaderChromeState()
    val swipe = rememberChapterSwipeState()
    val page = key(keys.page) {
        rememberSaveable(quote.blocks, saver = ChapterList.saver(quote.blocks)) {
            ChapterList(LazyListState(), quote.blocks)
        }
    }

    return remember(keys, quote, chrome, page, swipe, focus) {
        ReaderScreenState(keys, quote, chrome, page, swipe, focus)
    }.also { it.palette = palette }
}

/**
 * The keys of the chapter on the page: the [page] its list and its position go by, and the [chapterId] of the server
 * its community goes by, which the chapter may receive after its page showed.
 */
data class ChapterKeys(val page: Long, val chapterId: Long = page)

/** [kept] survives recreation. [passage] and [moved] belong only to the current visit. */
internal class ReaderPageVisit(
    val kept: PageOpening.Kept = PageOpening.Kept(null),
    var initialized: Boolean = false,
    var passage: Int = NO_BLOCK,
    var moved: Boolean = false,
)
