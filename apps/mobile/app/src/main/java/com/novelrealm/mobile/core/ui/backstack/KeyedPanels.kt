package com.novelrealm.mobile.core.ui.backstack

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.ViewModelStoreProvider
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner

/** The panels start from what the entry gives all its ViewModels, so what they share still belongs to the entry. */
private class PanelOwner(
    override val viewModelStore: ViewModelStore,
    entry: HasDefaultViewModelProviderFactory,
) : ViewModelStoreOwner, HasDefaultViewModelProviderFactory by entry

/**
 * The panels of an entry that shows one thing after another, such as the chapters of the reader. Their ViewModels leave
 * once another [key] takes the place of theirs, and stay while a screen covers the entry or the phone turns.
 */
@Composable
internal fun KeyedPanels(key: Long, content: @Composable () -> Unit) {
    val entry = checkNotNull(LocalViewModelStoreOwner.current)
    val stores = remember(entry) { ViewModelStoreProvider(entry.viewModelStore) }
    val owner = remember(stores, key) {
        check(entry is HasDefaultViewModelProviderFactory)

        PanelOwner(stores.getOrCreate(key), entry)
    }

    val current by rememberUpdatedState(key)

    DisposableEffect(stores, key) {
        onDispose { if (key != current) stores.clearKey(key) }
    }

    CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
}
