package com.novelrealm.mobile.feature.explore.migrationdialogs

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.migration.settings.MigrationFlag

/** Mihon's label of a flag. */
internal val MigrationFlag.label: Int get() = when (this) {
    MigrationFlag.Chapters -> R.string.migration_flag_chapters_label
    MigrationFlag.Categories -> R.string.migration_flag_categories_label
    MigrationFlag.CustomCover -> R.string.migration_flag_custom_cover_label
    MigrationFlag.Notes -> R.string.migration_flag_notes_label
}
