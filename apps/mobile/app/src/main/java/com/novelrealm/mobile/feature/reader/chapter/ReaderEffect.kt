package com.novelrealm.mobile.feature.reader.chapter

import android.os.Build
import android.view.View
import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.theme.materialDark
import com.novelrealm.mobile.core.preference.reader.ReaderTheme
import com.novelrealm.mobile.core.ui.opening.Opening
import com.novelrealm.mobile.core.ui.opening.OpeningTrace
import com.novelrealm.mobile.feature.reader.page.PageOpening
import com.novelrealm.mobile.feature.reader.page.ReaderScreenState
import com.novelrealm.mobile.feature.reader.page.UNMEASURED_PERCENT
import com.novelrealm.mobile.feature.reader.page.target
import com.novelrealm.mobile.feature.reader.passage.text.NO_BLOCK
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val LAYOUT_TIMEOUT_MILLIS = 3000L

@Composable
internal fun ReaderEffect(
    uiState: ReaderUiState,
    screen: ReaderScreenState,
    onAction: (ReaderAction) -> Unit,
    dark: Boolean = materialDark(),
) {
    val prefs = uiState.preferences
    val lightPaper = prefs.theme == ReaderTheme.LIGHT || prefs.theme == ReaderTheme.SEPIA
    val chromeVisible = screen.chrome.pageCovered || screen.chrome.barsVisible && !screen.quote.presented
    val send by rememberUpdatedState(onAction)

    KeepScreenOnEffect(prefs.keepScreenOn)
    SystemBarsEffect(
        lightBackground = if (chromeVisible) !dark else lightPaper,
        hide = prefs.fullscreen && !screen.chrome.pageCovered && (!screen.chrome.barsVisible || screen.quote.presented),
    )

    // Mihon counts the time read between a resume and a pause of the reader.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { send(ReaderAction.Resumed) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { send(ReaderAction.Paused) }

    ReadingPositionEffect(uiState, screen, onAction)
}

@Composable
private fun KeepScreenOnEffect(keepScreenOn: Boolean) {
    val view = LocalView.current
    LifecycleResumeEffect(view, keepScreenOn) {
        val original = view.keepScreenOn
        view.keepScreenOn = keepScreenOn
        onPauseOrDispose { view.keepScreenOn = original }
    }
}

@Composable
private fun SystemBarsEffect(lightBackground: Boolean, hide: Boolean) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    // The bars of the screen under the reader are read once: read again after a change of the reader's own, they
    // would be the reader's, the system applying a change of visibility a frame or more later.
    val previous = remember(window, view) { ReaderWindowBars(window, view, WindowInsetsControllerCompat(window, view)) }

    LifecycleResumeEffect(previous, lightBackground, hide) {
        previous.showReader(lightBackground, hide)
        onPauseOrDispose { previous.restore() }
    }
}

private class ReaderWindowBars(
    private val window: Window, view: View, private val controller: WindowInsetsControllerCompat,
) {
    private val status = controller.isAppearanceLightStatusBars
    private val navigation = controller.isAppearanceLightNavigationBars
    private val behavior = controller.systemBarsBehavior
    private val insets = ViewCompat.getRootWindowInsets(view)
    private val contrast = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && window.isNavigationBarContrastEnforced

    fun showReader(lightBackground: Boolean, hide: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.isAppearanceLightStatusBars = lightBackground
        controller.isAppearanceLightNavigationBars = lightBackground

        val bars = WindowInsetsCompat.Type.systemBars()

        if (hide) controller.hide(bars) else controller.show(bars)
    }

    fun restore() {
        controller.isAppearanceLightStatusBars = status
        controller.isAppearanceLightNavigationBars = navigation
        controller.systemBarsBehavior = behavior

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = contrast

        for (type in listOf(WindowInsetsCompat.Type.statusBars(), WindowInsetsCompat.Type.navigationBars())) {
            if (insets?.isVisible(type) == false) controller.hide(type) else controller.show(type)
        }
    }
}

/**
 * Completes the opening of the page once it shows: the discussion it opens on, which the page measures first; the
 * passage it opens on, highlighted, and brought on screen when the text placed it away from its index, unless the
 * member read on meanwhile. Then follows where they read, and moves to a position another device wrote. The place
 * itself the page takes in its first frame (`ChapterPage`).
 */
@Composable
private fun ReadingPositionEffect(uiState: ReaderUiState, screen: ReaderScreenState, onAction: (ReaderAction) -> Unit) {
    val send by rememberUpdatedState(onAction)
    val chapter = uiState.chapter
    val view = LocalView.current
    // The arrival of the community starts the effect below again: the highlight goes on through it.
    val scope = rememberCoroutineScope()
    val topInset = with(LocalDensity.current) { NrSize.bar.roundToPx() }

    LaunchedEffect(screen, uiState.isLoading) {
        if (uiState.isLoading || chapter == null || chapter.content.isBlank()) return@LaunchedEffect

        screen.swipe.reset()

        val opening = uiState.opening(screen)

        if (!screen.visit.initialized) {
            if (opening is PageOpening.Passage) scope.launch { screen.focus.highlight(opening.block) }

            screen.open(opening)
            OpeningTrace.endAfterDraw(Opening.Reader, view)
        } else if (screen.placedAway) {
            val block = screen.focus.requestedBlock

            scope.launch { screen.focus.highlight(block) }
            screen.showLocated(block, topInset)
        }

        launch { screen.followReading(opening, uiState.openedToRead) }
        screen.trackReadingPosition(chapter.id) { send(it) }
    }

    // A change of the type that leaves the page as it was, a theme, keeps no line to restore.
    LaunchedEffect(uiState.preferences, screen) {
        withFrameNanos { }
        screen.beforeReflow = null
    }

    if (uiState.failure != null) ReadOnEffect(uiState.failure, screen, onAction)

    PageMoveEffect(uiState.pulled, screen, onAction)
}

/**
 * Takes the banner of [failure] away once the member drags the page. A page that fits the screen has no other position
 * to tell, so its drag alone says that they read on.
 */
@Composable
private fun ReadOnEffect(failure: ReaderFailure, screen: ReaderScreenState, onAction: (ReaderAction) -> Unit) {
    val send by rememberUpdatedState(onAction)

    LaunchedEffect(screen, failure) {
        screen.page.state.interactionSource.interactions.first { it is DragInteraction.Start }
        send(ReaderAction.DismissFailure)
    }
}

/** Moves the page to a position another device wrote, and to the passage of a quote started off screen. */
@Composable
private fun PageMoveEffect(pulled: PulledPosition?, screen: ReaderScreenState, onAction: (ReaderAction) -> Unit) {
    val send by rememberUpdatedState(onAction)
    val topInset = with(LocalDensity.current) { NrSize.bar.roundToPx() }

    LaunchedEffect(screen, pulled) {
        val (index, offset) = screen.page.target(pulled?.position ?: return@LaunchedEffect)

        screen.page.state.scrollToItem(index, offset)
        send(ReaderAction.PulledShown(pulled.id))
    }

    // A quote started where the page does not show, from the thread of a passage, brings its passage on screen.
    LaunchedEffect(screen) {
        snapshotFlow { screen.quote.range?.start?.block }.filterNotNull().collect { block ->
            if (block !in screen.page.shownBlocks) screen.showPassage(block, topInset)
        }
    }
}

private suspend fun ReaderScreenState.open(opening: PageOpening) {
    when (opening) {
        PageOpening.Discussion -> scrollToDiscussion()
        is PageOpening.Passage -> {
            chrome.hideBars()
            visit.passage = opening.block
        }
        else -> Unit
    }

    visit.initialized = true
}

/** Whether the passage the page opened on turned out to be elsewhere in the text, once placed by its hashes. */
private val ReaderScreenState.placedAway: Boolean
    get() = visit.passage != NO_BLOCK && focus.requestedBlock != NO_BLOCK && focus.requestedBlock != visit.passage

/** Brings on screen the passage located at [block] after the page opened; a member who read on keeps their place. */
private suspend fun ReaderScreenState.showLocated(block: Int, topInset: Int) {
    visit.passage = block

    if (!visit.moved) showPassage(block, topInset)
}

private suspend fun ReaderScreenState.scrollToDiscussion() {
    val top = withTimeoutOrNull(LAYOUT_TIMEOUT_MILLIS) {
        snapshotFlow { discussionTop.takeIf { it > 0 } }.filterNotNull().first()
    } ?: return

    chrome.hideBars()
    page.state.scrollToItem(page.endItem, top)
}

private suspend fun ReaderScreenState.followReading(opening: PageOpening, toRead: Boolean) {
    var previous = UNMEASURED_PERCENT

    snapshotFlow { percent to page.position() }.collect { (current, position) ->
        if (previous == UNMEASURED_PERCENT && toRead) recordWhole(opening, position)

        recordReading(previous, current, position)
        previous = current
    }
}

/**
 * Tells where the member reads each time the page settles after they moved it: the reader writes it 2 s later, or at
 * once at the end of the text, which finishes the chapter.
 */
private suspend fun ReaderScreenState.trackReadingPosition(chapterId: Long, send: (ReaderAction) -> Unit) {
    snapshotFlow { Triple(page.state.isScrollInProgress, lastReadingPercent, lastReadingPosition) }
        .filter { (scrolling, percent, position) -> !scrolling && percent != UNMEASURED_PERCENT && position != null }
        .distinctUntilChanged { old, new -> old.second == new.second && old.third == new.third }
        .collect { (_, percent, position) -> send(ReaderAction.Read(chapterId, checkNotNull(position), percent)) }
}
