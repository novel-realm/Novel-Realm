package com.novelrealm.mobile.core.ui.backstack

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.SavedStateHandle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import com.novelrealm.mobile.core.ui.opening.OpeningTrace
import com.novelrealm.mobile.core.ui.opening.RoutePreparation
import kotlin.reflect.KClass
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable

// Removing a covered screen must not change the depth or the saved state of the screens above it.
@Serializable
internal data object ClosedEntry : NavKey

/**
 * A route at its place in a back stack. Its [contentKey] names the saved state and the ViewModels of its entry: the
 * same route opened twice, a novel reached again from a profile, keeps two entries apart by their depth.
 */
@Immutable
data class StackPlace(val depth: Int, val route: NavKey) {
    val contentKey: String get() = "$depth:$route"
}

/** The longest a push waits for what its screen draws first, past which the screen opens and reads it itself. */
private val PREPARATION_BUDGET = 120.milliseconds

/**
 * A back stack of routes, which Navigation 3 leaves to the app, saved with the screen. Its moves never pop the start
 * route, as Mihon's `Navigator.canPop`, so that nothing leaves an empty window. Each entry has a [SavedStateHandle] of
 * its own, [handleOf], for what a screen hands the entry under or over it, as Navigation 2's back stack entries had.
 * With a [scope], a route whose screen [RoutePreparation] reads ahead is pushed once that is read.
 */
@Stable
class RouteStack internal constructor(
    private val keys: MutableList<NavKey>,
    internal val entries: EntryHandles,
    private val scope: CoroutineScope? = null,
) {

    // The push waiting for its screen's first state: the pushes after it wait their turn behind it.
    private var waiting: Job? = null
    private var coming: NavKey? = null

    val routes: List<NavKey> get() = keys

    val top: NavKey get() = keys.last()

    val places: List<StackPlace> get() = keys.mapIndexedNotNull { depth, key ->
        if (key == ClosedEntry) null else StackPlace(depth, key)
    }

    internal fun replaceAt(depth: Int, route: NavKey?) {
        require(depth > 0)

        keys[depth] = route ?: ClosedEntry
        trim(keys.size)
    }

    /** Opens [route] over the others; the tap that asks for a traced screen starts the section of its opening. */
    fun push(route: NavKey) {
        OpeningTrace.begin(route)

        val before = waiting?.takeIf { it.isActive }
        val preparing = scope?.let { RoutePreparation.start(route) }?.takeUnless { it.isCompleted }

        if (scope == null || before == null && preparing == null) {
            keys.add(route)

            return
        }

        coming = route
        waiting = scope.launch {
            before?.join()
            withTimeoutOrNull(PREPARATION_BUDGET) { preparing?.join() }
            keys.add(route)
            coming = coming.takeUnless { it == route }
        }.apply { invokeOnCompletion { if (it != null) OpeningTrace.abandon(route) } }
    }

    /** Opens [route] unless it is on top or on its way there, as two quick touches would ask for it twice. */
    fun pushOnce(route: NavKey) {
        if (route != top && route != coming) push(route)
    }

    /** Opens [routes] over the others at once, as a tab that comes back: only the one shown opens. */
    fun pushAll(routes: List<NavKey>) {
        dropWaiting()
        keys.addAll(routes)
        routes.lastOrNull()?.let(OpeningTrace::begin)
    }

    /** Pops the top route, unless it is the start one, or the route still being prepared; says whether it did. */
    fun pop(): Boolean {
        if (dropWaiting()) return true

        val popped = keys.size > 1

        if (popped) trim(keys.lastIndex)

        return popped
    }

    /** Pops the routes above the last one of [route]'s class, and that one too when [inclusive]; without one, none. */
    fun popTo(route: KClass<out NavKey>, inclusive: Boolean = false) {
        dropWaiting()

        val index = keys.indexOfLast { route.isInstance(it) }

        if (index < 0) return

        val kept = (if (inclusive) index else index + 1).coerceAtLeast(1)

        trim(kept)
    }

    private fun trim(kept: Int) {
        while (keys.size > kept || top == ClosedEntry) keys.removeAt(keys.lastIndex)
    }

    /**
     * Opens [route] unless it shows already, as Navigation 2's `launchSingleTop`: over a route of the same class, the
     * new one takes its place, so that a link to another post opens that post.
     */
    fun pushSingleTop(route: NavKey) {
        when {
            top == route -> Unit
            top::class == route::class && keys.size > 1 -> {
                keys[keys.lastIndex] = route
                OpeningTrace.begin(route)
            }

            else -> push(route)
        }
    }

    /** Drops the push still waiting for its screen, as any other move of the stack comes first; says if one waited. */
    private fun dropWaiting(): Boolean {
        val pending = waiting?.takeIf { it.isActive } ?: return false

        pending.cancel()
        waiting = null
        coming = null

        return true
    }

    /** The saved state of the entry at [depth], which a screen fills before that entry shows, or after. */
    fun handleOf(depth: Int): SavedStateHandle = entries.handleOf(StackPlace(depth, keys[depth]).contentKey)
}

/** The back stack of a screen, which starts at [start] and is saved with it, its entries' handles included. */
@Composable
fun rememberRouteStack(start: NavKey): RouteStack {
    val keys: NavBackStack<NavKey> = rememberNavBackStack(start)
    val handles = rememberEntryHandles()
    val scope = rememberCoroutineScope()

    return remember(keys, handles, scope) { RouteStack(keys, handles, scope) }
}
