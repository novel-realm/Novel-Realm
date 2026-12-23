package com.novelrealm.mobile.feature.explore.migrationdialogs

/** Mihon's confirmation of a migration or a copy of the [total] novels of the list, [skipped] of them unmatched. */
internal data class MigrateAllPrompt(val copy: Boolean, val total: Int, val skipped: Int)
