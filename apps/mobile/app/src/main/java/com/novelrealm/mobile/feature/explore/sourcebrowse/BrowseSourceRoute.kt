package com.novelrealm.mobile.feature.explore.sourcebrowse

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * The browse of the source [sourceId], as Mihon's `BrowseSourceScreen`: its popular novels, its latest when [latest],
 * or a search of [query], which a [genre] tap turns into the filter of that genre when the source has one.
 */
@Serializable
data class BrowseSourceRoute(
    val sourceId: Long,
    val latest: Boolean = false,
    val query: String? = null,
    val genre: Boolean = false,
) : NavKey

/**
 * Where the browse leads: a novel of the phone's database, the site, the migration of a duplicate to the novel held,
 * and the categories.
 */
data class BrowseSourceNavigation(
    val onBack: () -> Unit,
    val onOpenNovel: (novelId: Long) -> Unit,
    val onOpenWebView: (url: String, source: BrowsedSource) -> Unit,
    val onMigrate: (fromNovelId: Long, toNovelId: Long) -> Unit = { _, _ -> },
    val onEditCategories: () -> Unit = {},
    /** In a migration, a tap picks the target and a long press opens its page. */
    val onPick: ((novelId: Long) -> Unit)? = null,
)
