package com.novelrealm.mobile.feature.reader.page

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.chaptertext.ChapterText
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.ui.readertext.TextAnchor
import com.novelrealm.mobile.feature.reader.chapter.ReaderAction
import com.novelrealm.mobile.feature.reader.passage.text.ChapterTextPanel
import com.novelrealm.mobile.feature.reader.passage.text.wordCount
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteSelectionState
import com.novelrealm.mobile.feature.reader.style.ReaderStyle

/**
 * The screens of the chapter composed ahead of the scroll, in idle frames, and kept behind it: wider than the list's
 * default, so that a paragraph taller than half a screen is ready before it shows.
 */
private const val AHEAD_SCREENS = 1.5f
private const val BEHIND_SCREENS = 0.75f

data class PageDisplay(
    val style: ReaderStyle,
    val showInTextComments: Boolean,
    val showInTextReactions: Boolean,
    val community: Community,
    val showInTextQuotes: Boolean,
)

/**
 * Where the community of a chapter stands: ready once the chapter has its id on the server, connecting while the
 * server learns of it, delayed when that takes too long or failed, for the whole novel or only for a chapter of one
 * the server knows, refused when the server refused the novel, or off when the server will not know the chapter. The
 * text reads alike in all of them.
 */
enum class Community { READY, CONNECTING, DELAYED, CHAPTER_DELAYED, REFUSED, OFF }

/** Where the page shows its chapter first. */
sealed interface PageOpening {
    /** At its top, its heading on screen. */
    data object Top : PageOpening

    /** At the position kept for it, on this phone or another. */
    data class Saved(val position: ChapterPosition) : PageOpening

    /** [shift] keeps a partial line in place until the text reflows. [below] locates a discussion under the text. */
    data class Kept(val anchor: TextAnchor?, val below: Int? = null, val lineSize: IntSize = IntSize.Zero,
        val shift: Int = 0) : PageOpening

    /** At a passage, just under the top bar. */
    data class Passage(val block: Int) : PageOpening

    /** At the discussion under the chapter. */
    data object Discussion : PageOpening
}

data class ChapterPageContent(
    val chapter: ChapterText,
    val next: Chapter?,
    val display: PageDisplay,
    val isRead: Boolean = false,
    /** Whether the page spreads under the system bars, which sets the room it has. */
    val fullscreen: Boolean = false,
    /** Where the page shows the chapter first. */
    val opening: PageOpening = PageOpening.Top,
)

/**
 * The chapter as a list: its heading, one item per paragraph, then its end with the discussion. The first frame
 * composes what shows at the opening place only, and the list composes the rest in idle frames as the reader goes.
 */
@Composable
internal fun ChapterPage(
    content: ChapterPageContent,
    screen: ReaderScreenState,
    onAction: (ReaderAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = content.display.style
    val page = screen.page
    val words = remember(content.chapter.content) { wordCount(content.chapter.content) }
    val type = rememberPageType(style, content.fullscreen)
    val topInset = with(LocalDensity.current) { NrSize.bar.roundToPx() }
    val cacheWindow = remember { LazyLayoutCacheWindow(AHEAD_SCREENS, BEHIND_SCREENS, true) }
    val margin = Modifier.padding(horizontal = style.horizontalPadding)

    // Before the list is measured, so that its first frame shows the opening place, or after a change of type the
    // line that was on top.
    SideEffect {
        page.type = type

        if (!screen.placed) {
            screen.placed = true
            page.open(content.opening, topInset)
        }

        screen.beforeReflow?.takeIf { it.type != type }?.let { reflow ->
            screen.beforeReflow = null
            page.requestScrollTo(reflow.anchor)
        }
    }

    ChapterTextPanel(screen = screen, display = content.display) { gestures, paragraph ->
        LazyColumn(
            modifier = modifier
                .onPlaced { coordinates ->
                    page.coordinates = coordinates
                    page.viewport = Rect(coordinates.positionInRoot(), coordinates.size.toSize())
                }
                .onLayoutRectChanged { bounds ->
                    page.viewport = Rect(bounds.positionInRoot.toOffset(),
                        IntSize(bounds.width, bounds.height).toSize())
                }
                .then(gestures),
            state = page.state,
            cacheWindow = cacheWindow,
        ) {
            item(key = "heading", contentType = "heading") {
                Column(margin) {
                    Spacer(Modifier.height(NrSpace.xxl))
                    style.appearance.ChapterHeading(chapter = content.chapter, wordCount = words,
                        foreground = style.foreground)
                    Spacer(Modifier.height(NrSpace.xxl + NrSpace.hair))
                }
            }

            items(count = screen.blocks.size, key = { "p$it" }, contentType = { "paragraph" }) { index ->
                PinWhileSelected(screen.quote, index)

                Column(margin) {
                    if (index > 0) Spacer(Modifier.height(style.paragraphSpacing))
                    paragraph(index)
                }
            }

            item(key = "end", contentType = "end") {
                Column(margin) {
                    Spacer(Modifier.height(NrSpace.xxl + NrSpace.xl))
                    ChapterEndSection(content = content, screen = screen, onAction = onAction)
                    Spacer(Modifier.height(NrSize.twoLineRow + NrSpace.md))
                }
            }
        }
    }
}

/** Places the list at [opening] from its next layout, its first one. */
private fun ChapterList.open(opening: PageOpening, topInset: Int) {
    when (opening) {
        PageOpening.Top -> Unit
        is PageOpening.Saved -> requestScrollTo(opening.position)
        is PageOpening.Kept -> requestScrollTo(opening)
        // The text of a passage shows under the top bar, below the gap its item starts with.
        is PageOpening.Passage -> state.requestScrollToItem(item(opening.block.coerceIn(blocks.indices)),
            gapAbove(opening.block) - topInset)
        PageOpening.Discussion -> state.requestScrollToItem(endItem)
    }
}

/**
 * Keeps the paragraph composed while the selection covers it, as `SelectionContainer` does for its lazy items: its
 * highlight and the tween of it survive a scroll that takes it off screen.
 */
@Composable
private fun PinWhileSelected(quote: QuoteSelectionState, index: Int) {
    val selected by remember(quote, index) {
        derivedStateOf { quote.drawn?.let { index in it.start.block..it.end.block } == true }
    }

    val container = LocalPinnableContainer.current

    if (selected && container != null) {
        DisposableEffect(container) {
            val handle = container.pin()

            onDispose { handle.release() }
        }
    }
}

/**
 * The type of the page: the reader's style, its margins, and the room the window leaves the list before the list is
 * first laid out.
 */
@Composable
private fun rememberPageType(style: ReaderStyle, fullscreen: Boolean): PageType {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val window = LocalWindowInfo.current.containerSize
    val insets = readerPageInsets(fullscreen)

    return with(density) {
        val estimate = IntSize(
            window.width - insets.getLeft(density, direction) - insets.getRight(density, direction),
            window.height - insets.getTop(density) - insets.getBottom(density),
        )

        PageType(measurer, style.textStyle, style.horizontalPadding.roundToPx(), style.paragraphSpacing.roundToPx(),
            lineHeightOf(style.textStyle), estimate)
    }
}

@Composable
@ReadOnlyComposable
private fun lineHeightOf(style: TextStyle): Float = with(LocalDensity.current) {
    if (style.lineHeight.isSp) style.lineHeight.toPx() else style.fontSize.toPx() * DEFAULT_LINE_HEIGHT_EM
}

/** The line height of a style that leaves it unspecified, in ems. */
private const val DEFAULT_LINE_HEIGHT_EM = 1.5f

/**
 * The room the page leaves around itself, as Mihon's reader does: the system bars, or in full screen the camera alone,
 * the system bars coming and going there with the reader's. The reader's bars lay over the page, which never moves
 * when they show or hide.
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun readerPageInsets(fullscreen: Boolean): WindowInsets =
    if (fullscreen) WindowInsets.displayCutout
    else WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)
