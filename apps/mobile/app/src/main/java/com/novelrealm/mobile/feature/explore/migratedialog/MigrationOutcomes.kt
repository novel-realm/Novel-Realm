package com.novelrealm.mobile.feature.explore.migratedialog

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.migration.migrate.MigrateNovelUseCase
import com.novelrealm.mobile.core.data.migration.migrate.MigrationResult
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.source.catalogue.sourceResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.siteerror.siteErrorText

/** Moves [current] to [target], keeping [current] in the library when [copy]; null once done, else why it was not. */
internal suspend fun MigrateNovelUseCase.move(current: Novel, target: Novel, copy: Boolean): UiText? {
    val outcome = sourceResult { invoke(current, target, replace = !copy) }

    return outcome.fold({ result ->
        when (result) {
            MigrationResult.Migrated -> null
            MigrationResult.IncompleteTarget -> UiText.Resource(R.string.migration_incomplete_target_message)
            MigrationResult.SourceMissing -> UiText.Resource(R.string.migration_source_missing_message)
        }
    }, ::siteErrorText)
}
