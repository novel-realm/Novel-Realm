package com.novelrealm.mobile.feature.explore.migrationlist

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Mihon's migration list of the novels [novelIds], their ids joined by commas, each searched on the target sources
 * with [extraQuery] added to every query.
 */
@Serializable
data class MigrationListRoute(val novelIds: String, val extraQuery: String = "") : NavKey {
    constructor(novelIds: List<Long>, extraQuery: String) : this(novelIds.joinToString(","), extraQuery)
}

/** The novels of a route, in its order. */
internal fun MigrationListRoute.ids(): List<Long> = novelIds.split(",").mapNotNull(String::toLongOrNull)

/** Where the list leads: the page of a novel of the library or of a source, and the manual search of a novel. */
data class MigrationListNavigation(
    val onBack: () -> Unit,
    val onOpenNovel: (novelId: Long) -> Unit,
    val onOpenSourceNovel: (novelId: Long) -> Unit,
    val onSearchManually: (novelId: Long) -> Unit,
    /** Takes the library novel id and its chosen target id from this list's entry once. */
    val takePick: () -> LongArray?,
)
