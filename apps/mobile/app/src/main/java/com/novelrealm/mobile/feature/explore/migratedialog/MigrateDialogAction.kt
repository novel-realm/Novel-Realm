package com.novelrealm.mobile.feature.explore.migratedialog

import com.novelrealm.mobile.core.data.migration.settings.MigrationFlag

sealed interface MigrateDialogAction {

    data class ToggleFlag(val flag: MigrationFlag) : MigrateDialogAction

    /** Moves the novel, or adds the new one beside it when [copy]. */
    data class Migrate(val copy: Boolean) : MigrateDialogAction
}
