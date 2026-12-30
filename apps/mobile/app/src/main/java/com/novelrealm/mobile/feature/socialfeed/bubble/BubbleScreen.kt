package com.novelrealm.mobile.feature.socialfeed.bubble

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.rememberLifecycleOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.designsystem.surface.NrBarsLook
import com.novelrealm.mobile.core.designsystem.surface.NrSystemBars
import com.novelrealm.mobile.core.designsystem.theme.materialDark
import com.novelrealm.mobile.feature.socialfeed.bubblemotion.BubbleSurface
import com.novelrealm.mobile.feature.socialfeed.bubblemotion.rememberBubbleMotion
import com.novelrealm.mobile.feature.socialfeed.writing.BubbleEditor
import com.novelrealm.mobile.feature.socialfeed.writing.BubbleSheets

@Composable
internal fun BubbleScreen(navigation: BubbleNavigation, depth: Int, model: BubbleViewModel = viewModel(
    viewModelStoreOwner = rememberViewModelStoreOwner(), factory = BubbleViewModel.Factory),
    content: @Composable (BubbleNavigation.Host) -> Unit) {
    val state by model.uiState.collectAsStateWithLifecycle()
    val send = remember(model) { model::onAction }
    val restored = rememberSaveable(saver = bubbleSaver { model.uiState.value }) { RestoredBubble(null) }
    SideEffect(restored) { restored.start?.let(send) }

    val currentDepth by rememberUpdatedState(depth)
    var editorDepth by rememberSaveable { mutableIntStateOf(depth) }
    val host = remember(model) {
        BubbleNavigation.Host(BubbleDock(), { send(BubbleAction.Close) }) {
            if (editorDepth < currentDepth) send(BubbleAction.Close)

            editorDepth = currentDepth
            send(BubbleAction.Start(it))
        }
    }

    val dock = host.dock

    CoveredPage(host, state.pageLifecycle(dock.blocked), content)

    // An external link can cover the editor. Back restores the same draft and drawer.
    if (state.active && depth > editorDepth) {
        SideEffect { dock.blocked = false }

        return
    }

    val motion = rememberBubbleMotion(state, send)
    val blocked = state.active || motion.progress > 0f

    SideEffect { dock.blocked = blocked }

    EditorBars(state.active)

    PublicationEffect(state, dock, navigation)

    if (dock.visible || blocked) {
        val toggle = {
            if (state.active) send(BubbleAction.Close) else host.open(BubbleNavigation.Feed)
        }

        BubbleSurface(motion, dock, toggle) { BubbleEditor(state, motion, send, navigation) }
    }

    BubbleSheets(state, send, navigation)
}

private class RestoredBubble(val start: BubbleAction.Start?)

/** The session owns the saved opening. The editor's temporary ViewModel store leaves with the process. */
private fun bubbleSaver(current: () -> BubbleUiState) = Saver<RestoredBubble, String>(
    save = { current().reopening?.let { start -> bookRefJson.encodeToString(start) } },
    restore = { RestoredBubble(bookRefJson.decodeFromString<BubbleAction.Start>(it)) },
)

/** A chapter read in full screen has no status bar: the keyboard would draw its own strip where the bar goes. */
@Composable
private fun EditorBars(active: Boolean) {
    if (active) NrSystemBars(NrBarsLook(lightBackground = !materialDark()))
}

/** Redraw the post as the edit closes. Resume polling only when the page can take input again. */
internal fun BubbleUiState.pageLifecycle(blocked: Boolean): Lifecycle.State = when {
    !blocked -> Lifecycle.State.RESUMED
    editing && !active -> Lifecycle.State.STARTED
    else -> Lifecycle.State.CREATED
}

/** The retained tab can register a back handler later than the root, just as it does under a novel. */
@Composable
private fun CoveredPage(host: BubbleNavigation.Host, lifecycle: Lifecycle.State,
    content: @Composable (BubbleNavigation.Host) -> Unit) {
    val blocked = host.dock.blocked
    val hidden = if (blocked) Modifier.clearAndSetSemantics {}.focusProperties { canFocus = false }
        else Modifier
    val owner = rememberLifecycleOwner(lifecycle)

    CompositionLocalProvider(LocalLifecycleOwner provides owner) {
        Box(Modifier.fillMaxSize().then(hidden)) { content(host) }
    }
}

@Composable
private fun PublicationEffect(state: BubbleUiState, dock: BubbleDock, navigation: BubbleNavigation) {
    val focus = LocalFocusManager.current

    SideEffect(state.active, state.published) {
        if (!state.active && state.ready) focus.clearFocus(force = true)

        if (state.published) {
            dock.published = true
            navigation.published()
        }
    }
}
