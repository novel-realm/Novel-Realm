package com.novelrealm.mobile.feature.explore.migrationlist

sealed interface MigrationListAction {

    data class PickFromSource(val novelId: Long, val targetId: Long) : MigrationListAction

    /** Mihon's « Don't migrate »: the novel leaves the list. */
    data class Skip(val novelId: Long) : MigrationListAction

    /** Mihon's « Migrate now » and « Copy now »: the novel moves at once, keeping the old entry when [copy]. */
    data class MigrateNow(val novelId: Long, val copy: Boolean) : MigrationListAction

    data class ShowMigrateDialog(val copy: Boolean) : MigrationListAction

    data class MigrateAll(val copy: Boolean) : MigrationListAction

    data object CancelMigrate : MigrationListAction

    data object ShowExitDialog : MigrationListAction

    data object DismissDialog : MigrationListAction

    /** The library is read again after it failed to load. */
    data object Retry : MigrationListAction
}
