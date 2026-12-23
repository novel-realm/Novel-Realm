package com.novelrealm.mobile.feature.explore.migratesearch

import com.novelrealm.mobile.feature.explore.globalsearch.GlobalSearchUiState

/**
 * The manual search of a migration: opened [fromList], the novel [picked] is left for the list under it, which the
 * search then goes back to.
 */
data class MigrateSearchUiState(
    val search: GlobalSearchUiState = GlobalSearchUiState(searchQuery = null, pinnedOnly = false, picking = true),
    val fromList: Boolean = false,
    val picked: Boolean = false,
)
