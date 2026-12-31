package com.novelrealm.mobile.feature.reader.overlay

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.hidingheader.nrQuickScroll
import com.novelrealm.mobile.core.designsystem.keyboard.nrFocusRing
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.feature.reader.chapter.ReaderAction
import com.novelrealm.mobile.feature.reader.chapter.ReaderUiState
import com.novelrealm.mobile.feature.reader.chapter.opening
import com.novelrealm.mobile.feature.reader.page.ChapterPage
import com.novelrealm.mobile.feature.reader.page.ChapterPageContent
import com.novelrealm.mobile.feature.reader.page.ReaderScreenState
import com.novelrealm.mobile.feature.reader.page.paragraphAt
import com.novelrealm.mobile.feature.reader.page.readerPageInsets
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.style.ReaderStyle
import com.novelrealm.mobile.feature.reader.swipe.ChapterSwipe
import com.novelrealm.mobile.feature.reader.swipe.ChapterSwipeLayout
import com.novelrealm.mobile.feature.reader.swipe.SwipeDirection
import kotlinx.coroutines.flow.first

internal val ReaderScreenState.barsShown: Boolean
    get() = chrome.barsVisible && !quote.presented && quoteCard == null

internal fun ReaderScreenState.dismissControls() {
    if (chrome.pageCovered) return

    chrome.hideBars()
    quote.closeCard()
}

/** What a touch on the page acts on. */
private enum class PageTarget(val dismissible: Boolean) {
    PANEL(false), CARD(true), SELECTION(true), BARS(true), TEXT(false)
}

private val ReaderScreenState.pageTarget: PageTarget
    get() = when {
        chrome.pageCovered -> PageTarget.PANEL
        quoteCard != null -> PageTarget.CARD
        quote.active -> PageTarget.SELECTION
        chrome.barsVisible -> PageTarget.BARS
        else -> PageTarget.TEXT
    }

internal val ReaderScreenState.readingText: Boolean
    get() = pageTarget == PageTarget.TEXT && !quote.presented && !inDiscussion

internal fun ReaderScreenState.availableQuotes(index: Int): List<KeptQuote> =
    if (pageTarget == PageTarget.TEXT) quote.lines.inBlock(index) else emptyList()

/** The end section can be composed ahead of the reader. Only its bottom reaching the screen shows the bars. */
@Composable
internal fun LastChapterEffect(screen: ReaderScreenState) {
    val list = screen.page.state
    var reached by rememberSaveable(screen.pageKey) { mutableStateOf(false) }

    LaunchedEffect(screen) {
        snapshotFlow { list.layoutInfo.totalItemsCount }.first { it > screen.page.endItem }
        snapshotFlow { !list.canScrollForward }.collect { atEnd ->
            if (atEnd && !reached && screen.pageTarget == PageTarget.TEXT) screen.chrome.showBars()

            reached = atEnd
        }
    }
}

internal fun ReaderScreenState.tapPage(position: Offset? = null, showQuotes: Boolean = true) {
    when (pageTarget) {
        PageTarget.PANEL -> return
        PageTarget.CARD -> dismissControls()
        PageTarget.SELECTION -> quote.clear()
        PageTarget.BARS -> chrome.hideBars()
        PageTarget.TEXT -> {
            val touched = if (showQuotes && position != null) quoteAt(position) else null

            if (touched == null) chrome.showBars() else quote.openCard(touched)
        }
    }
}

private fun ReaderScreenState.quoteAt(position: Offset): KeptQuote? {
    if (keptQuotes.quotes.isEmpty()) return null

    return page.paragraphAt(position)?.let { (index, local) ->
        page.textLayout(index)?.let { quote.lines.at(index, local, it) }
    }
}

@Composable
internal fun NrAppearance.ReaderPageArea(
    uiState: ReaderUiState,
    screen: ReaderScreenState,
    style: ReaderStyle,
    onAction: (ReaderAction) -> Unit,
) {
    val chapter = uiState.chapter ?: return
    val fullscreen = uiState.preferences.fullscreen

    this.ChapterSwipeLayout(
        swipe = ChapterSwipe(
            enabled = !screen.chrome.pageCovered && !screen.quote.active,
            previous = uiState.previousChapter, next = uiState.nextChapter, foreground = style.foreground,
            onOpen = { onAction(if (it == SwipeDirection.PREVIOUS) ReaderAction.OpenPrevious
                else ReaderAction.OpenNext) },
        ),
        state = screen.swipe,
        modifier = Modifier.readerVolumeKeys(screen, uiState.preferences, style)
            .readerPageControls(screen, uiState.preferences.volumeKeys),
    ) { offset ->
        // A reused paragraph can link one chapter's measured list to the next through its quote layout.
        key(screen.pageKey) {
            ChapterPage(
                content = ChapterPageContent(chapter, uiState.nextChapter, uiState.display(style), uiState.isRead,
                    fullscreen, uiState.opening(screen)),
                screen = screen, onAction = onAction,
                modifier = Modifier.fillMaxSize().then(offset).windowInsetsPadding(readerPageInsets(fullscreen))
                    .nrQuickScroll(screen.barsShown || screen.quoteCard != null, screen::dismissControls),
            )
        }
    }
}

internal fun Modifier.readerEscape(screen: ReaderScreenState) = onKeyEvent { event ->
    if (event.key != Key.Escape || !screen.pageTarget.dismissible) return@onKeyEvent false

    if (event.type == KeyEventType.KeyUp) screen.tapPage()

    true
}

@Composable
internal fun Modifier.readerPageControls(screen: ReaderScreenState, volumeKeys: Boolean = false): Modifier {
    val label = stringResource(when {
        screen.quoteCard != null || screen.quote.active -> R.string.common_close
        screen.barsShown -> R.string.reader_bar_hide_controls_description
        else -> R.string.reader_bar_show_controls_description
    })

    val page = remember { FocusRequester() }
    val touch = LocalInputModeManager.current.inputMode == InputMode.Touch
    val target = screen.pageTarget

    // Escape can be the first keystroke after a tap or after settings uncover the bars on a resized page.
    val reading = volumeKeys && screen.readingText
    val focusControls = target == PageTarget.BARS || touch && target.dismissible
    SideEffect(target, touch, reading) {
        if (reading || focusControls) page.requestFocus()
    }

    return focusRequester(page).semantics {
        contentDescription = label
        onClick {
            screen.tapPage()
            true
        }
    }.onKeyEvent { event ->
        val activate = event.key == Key.Enter || event.key == Key.Spacebar || event.key == Key.DirectionCenter

        if (activate && event.type == KeyEventType.KeyUp) screen.tapPage()

        activate
    }.nrFocusRing(LocalContentColor.current).focusable()
}
