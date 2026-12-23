package com.novelrealm.mobile.core.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.Scene
import com.novelrealm.mobile.core.ui.backstack.stackPlace

/** A transition of a NavDisplay between two scenes. */
typealias SceneTransition = AnimatedContentTransitionScope<Scene<NavKey>>.() -> ContentTransform

/** The transitions of a NavDisplay: [push] for a screen opened, [pop] for a screen closed, by back too. */
data class SceneTransitions(val push: SceneTransition, val pop: SceneTransition)

/** The route a scene shows on top, for a transition that depends on where it leads. */
val Scene<NavKey>.topRoute: NavKey? get() = entries.lastOrNull()?.stackPlace?.route

/**
 * Shows the top of [entries], a back stack, in a NavDisplay, and composes its retained screens under it. A screen the
 * display does not show is neither measured, placed nor drawn, and keeps only its composition. Back, predictive back
 * included, pops through [onBack], with the [transitions] of a pop.
 */
@Composable
fun RetainedDisplay(entries: List<NavEntry<NavKey>>, onBack: () -> Unit, transitions: SceneTransitions,
    modifier: Modifier = Modifier) {
    val retained = remember { RetainedScreens() }
    val windows = remember(entries) { entries.map(retained::windowOf) }

    Box(modifier.fillMaxSize()) {
        StartedNavDisplay(windows, onBack, transitions, Modifier.fillMaxSize())

        RetainedLayers(retained, entries, Modifier.zIndex(-1f))
    }
}

/**
 * The retained screens kept composed: the start of the back stack, the shell that almost every move goes back to, and
 * its two top entries, then those leaving it until their transition ends. An entry keeps its last state once it left,
 * until the display no longer draws it.
 */
@Composable
private fun RetainedLayers(retained: RetainedScreens, entries: List<NavEntry<NavKey>>, modifier: Modifier = Modifier) {
    val known = remember { mutableMapOf<Any, NavEntry<NavKey>>() }
    val byKey = known + entries.associateBy { it.contentKey }
    val keys = entries.map { it.contentKey }
    val top = keys.last()
    val near = listOfNotNull(keys.first(), keys.getOrNull(keys.lastIndex - 1), top).distinct()
    val shown = shownEntries(top, retained.drawn.toList())
    val composed = remember { mutableSetOf<Any>() }
    val kept = keptEntries(near, shown, composed) { byKey[it]?.isRetained == true }

    SideEffect {
        val live = (keys + shown).toSet()

        composed.clear()
        composed.addAll(kept)
        known.clear()
        known.putAll(byKey.filterKeys { it in live })
        retained.keepWindows(live)
    }

    Box(modifier.fillMaxSize()) {
        kept.forEach { contentKey ->
            key(contentKey) { RetainedLayer(retained, byKey.getValue(contentKey), contentKey in shown) }
        }
    }
}

@Composable
private fun RetainedLayer(retained: RetainedScreens, entry: NavEntry<NavKey>, shown: Boolean) {
    val contentKey = entry.contentKey
    val layer = rememberGraphicsLayer()
    val lifecycle = rememberLayerLifecycle(shown, retained.windowOf(contentKey))
    var focused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current

    DisposableEffect(contentKey, layer) {
        retained.attach(contentKey, layer)
        onDispose { retained.detach(contentKey) }
    }

    // A disposed screen took its focus, and the keyboard, with it; a hidden one gives them up.
    SideEffect(shown) { if (!shown && focused) focus.clearFocus(force = true) }

    // A hidden screen is only created, which turns off its back handlers and the one of a StartedNavDisplay in it. It
    // keeps the back dispatcher of the window: one of its own would reach the sheets it opens too, which back reaches
    // through their own windows, so they would never hear it.
    CompositionLocalProvider(LocalLifecycleOwner provides lifecycle) {
        val frame = Modifier.recordInto(layer, shown).graphicsLayer().onFocusChanged { focused = it.hasFocus }

        ShownOnly(shown, frame) { entry.Content() }
    }
}

/**
 * The lifecycle of a retained screen, as Navigation 2 gave its entry: the one the display gives its picture while it
 * draws it, started while it opens and before the display draws it, and created while it is covered.
 */
@Composable
private fun rememberLayerLifecycle(shown: Boolean, window: LifecycleOwner?): LifecycleOwner {
    val around = LocalLifecycleOwner.current.lifecycle
    val outer by around.currentStateAsState()
    val drawn = window?.lifecycle?.currentStateAsState()?.value
    val owner = remember { LayerLifecycle() }
    val target = when {
        !shown -> Lifecycle.State.CREATED
        drawn == null -> Lifecycle.State.STARTED
        else -> drawn
    }

    SideEffect { owner.moveTo(minOf(target, outer).coerceAtLeast(Lifecycle.State.CREATED)) }
    DisposableEffect(owner) { onDispose { owner.destroy() } }

    // A rotation destroys the activity, then disposes of its screens: one not destroyed by then would pass for a screen
    // closed for good, and lose its ViewModels.
    DisposableEffect(owner, around) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_DESTROY) owner.destroy() }

        around.addObserver(observer)
        onDispose { around.removeObserver(observer) }
    }

    return owner
}

private class LayerLifecycle : LifecycleOwner {
    private val registry = LifecycleRegistry(this)

    override val lifecycle: Lifecycle get() = registry

    fun moveTo(state: Lifecycle.State) {
        if (registry.currentState != Lifecycle.State.DESTROYED) registry.currentState = state
    }

    fun destroy() {
        if (registry.currentState != Lifecycle.State.INITIALIZED) registry.currentState = Lifecycle.State.DESTROYED
    }
}

/**
 * Lays [content] out only while [shown]. A hidden screen places none of its children, which takes its whole tree out
 * of layout and drawing: a state it reads, such as the system bars the reader hides, then measures nothing of it. A
 * layout modifier that skipped its content would leave that content placed, and measured again at every frame of the
 * bars' animation.
 */
@Composable
private fun ShownOnly(shown: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Layout(content, modifier) { measurables, constraints ->
        if (!shown) return@Layout layout(constraints.minWidth, constraints.minHeight) {}

        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }
        val width = (placeables.maxOfOrNull { it.width } ?: 0).coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = (placeables.maxOfOrNull { it.height } ?: 0).coerceIn(constraints.minHeight, constraints.maxHeight)

        layout(width, height) { placeables.forEach { it.place(0, 0) } }
    }

/**
 * The screen draws into [layer] only, and only while [shown]; the NavDisplay's window draws that layer, through its
 * own transitions. The screen keeps a layer of its own under it, so that a frame which draws the window again only
 * records a reference to the screen, not the whole screen.
 */
private fun Modifier.recordInto(layer: GraphicsLayer, shown: Boolean): Modifier = drawWithContent {
    if (shown) layer.record { this@drawWithContent.drawContent() }
}
