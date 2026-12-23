package com.novelrealm.mobile.feature.explore.migratedialog

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Mihon's dialog of one migration, over the screen that asks for it: the novel [fromNovelId] of the library moves to
 * [toNovelId]. Opened [fromSearch], the member picked the target of the novel they migrate; otherwise they were adding
 * the target when a duplicate of the library showed.
 */
@Serializable
data class MigrateDialogRoute(val fromNovelId: Long, val toNovelId: Long, val fromSearch: Boolean = false) : NavKey

/** Where the dialog leads: to the page of the novel the member does not have before them, and away once it is done. */
data class MigrateDialogNavigation(val onShow: () -> Unit, val onMigrated: () -> Unit)
