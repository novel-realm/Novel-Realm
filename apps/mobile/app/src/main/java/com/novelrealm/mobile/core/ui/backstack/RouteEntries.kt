package com.novelrealm.mobile.core.ui.backstack

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.get
import androidx.navigation3.runtime.metadata
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator

/** The key of an entry's metadata that holds its route at its place in the back stack. */
object StackPlaceKey : NavMetadataKey<StackPlace>

/** The key of an entry's metadata that holds the arguments its ViewModels start from. */
object RouteArgumentsKey : NavMetadataKey<RouteArguments<*>>

/** The route of an entry of [rememberRouteEntries], at its place in its back stack. */
val NavEntry<*>.stackPlace: StackPlace? get() = metadata[StackPlaceKey]

/**
 * The entries of [routes], as [provider] builds them, each with its saved state, its ViewModels, cleared once it leaves
 * the back stack, and its [EntryHandles] handle. A route the screen keeps aside, such as a tab left for another one,
 * keeps all of these while it stays among [routes].
 */
@Composable
fun rememberRouteEntries(routes: List<StackPlace>, handles: EntryHandles,
    provider: (NavKey) -> NavEntry<NavKey>): List<NavEntry<NavKey>> {
    // An entry keeps its instance while it stays: a new one would be a new scene, and its screen would pause.
    val built = remember(provider) { mutableMapOf<String, NavEntry<NavKey>>() }
    val entries = remember(routes, built) {
        val stacked = routes.distinctBy { it.contentKey }

        built.keys.retainAll(stacked.map { it.contentKey }.toSet())
        stacked.map { route -> built.getOrPut(route.contentKey) { stackedEntry(route, provider(route.route)) } }
    }

    val saveable = rememberSaveableStateHolderNavEntryDecorator<NavKey>()
    val viewModels = rememberViewModelStoreNavEntryDecorator<NavKey>()
    val decorators = remember(saveable, viewModels, handles) { listOf(saveable, viewModels, EntryScope(handles)) }

    return rememberDecoratedNavEntries(entries, decorators)
}

private fun stackedEntry(stacked: StackPlace, entry: NavEntry<NavKey>): NavEntry<NavKey> =
    NavEntry(stacked.route, stacked.contentKey, entry.metadata + metadata { put(StackPlaceKey, stacked) }) {
        entry.Content()
    }

/**
 * Gives an entry's content ViewModels that start from the arguments of its route, and hold its handle, which leaves
 * with the entry.
 */
private class EntryScope(handles: EntryHandles) : NavEntryDecorator<NavKey>(
    onPop = { contentKey -> handles.forget(contentKey.toString()) },
    decorate = { entry -> ScopedContent(entry, handles) },
)

@Composable
private fun ScopedContent(entry: NavEntry<NavKey>, handles: EntryHandles) {
    val contentKey = entry.contentKey.toString()
    val entryOwner = checkNotNull(LocalViewModelStoreOwner.current) { "The entry $contentKey has no ViewModels" }
    val arguments = entry.metadata[RouteArgumentsKey]
    val application = LocalContext.current.applicationContext as Application
    val handle = handles.handleOf(contentKey)
    val owner = remember(entryOwner, arguments, handle) {
        RouteViewModelOwner(entryOwner, application, arguments, handle)
    }

    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { entry.Content() }
}
