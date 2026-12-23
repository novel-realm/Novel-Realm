package com.novelrealm.mobile.core.data.migration.search

import com.novelrealm.mobile.core.data.novel.Novel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The row [target] the member picked by hand for the novel [novelId] of a migration list. */
data class MigrationPick(val novelId: Long, val target: Novel)

/**
 * Mihon's result of the manual search: the search screen leaves the pick here and closes, and the migration list
 * under it takes it for the novel it names.
 */
class MigrationPickStore {
    private val state = MutableStateFlow<MigrationPick?>(null)

    val pick: StateFlow<MigrationPick?> = state.asStateFlow()

    fun leave(pick: MigrationPick) {
        state.value = pick
    }

    fun take(pick: MigrationPick) {
        state.compareAndSet(pick, null)
    }
}
