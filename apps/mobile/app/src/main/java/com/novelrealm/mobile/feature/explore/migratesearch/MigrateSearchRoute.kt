package com.novelrealm.mobile.feature.explore.migratesearch

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Mihon's manual search of the target sources for the novel [novelId] of the library. Opened [fromList], the novel
 * picked becomes its match in the migration list under it; otherwise the dialog of one migration opens on it.
 */
@Serializable
data class MigrateSearchRoute(val novelId: Long, val fromList: Boolean = false) : NavKey

/** Where the manual search leads: back, the page of a novel of a source, and the dialog that migrates to a novel. */
data class MigrateSearchNavigation(
    val onBack: () -> Unit,
    val onOpenSourceNovel: (novelId: Long) -> Unit,
    val onMigrate: (toNovelId: Long) -> Unit,
)
