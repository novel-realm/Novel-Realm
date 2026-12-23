// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/mihon/feature/migration/list/MigrationListViewModel.kt
// (State, Dialog) and list/models/MigratingManga.kt.
// Modified for Novel Realm: the result is a novel of a source with its chapters; a novel whose move failed stays in
// the list with the reason.
package com.novelrealm.mobile.feature.explore.migrationlist

import com.novelrealm.mobile.core.data.migration.search.Candidate
import com.novelrealm.mobile.core.data.migration.search.MigratedNovel
import com.novelrealm.mobile.core.data.novel.NovelCover
import com.novelrealm.mobile.core.designsystem.text.UiText

/** What the search of the target sources found for a novel. */
sealed interface MatchResult {

    data object Searching : MatchResult

    data object NotFound : MatchResult

    data class Found(val candidate: Candidate) : MatchResult
}

/** A novel of the list: what it is now, where it comes from, how far it goes, and its match. */
data class MigratingNovel(
    val novel: MigratedNovel,
    val cover: NovelCover?,
    val sourceName: String,
    val chapterCount: Long,
    val latestNumber: Float?,
    val result: MatchResult = MatchResult.Searching,
    val error: UiText? = null,
) {
    val id: Long get() = novel.novelId
}

sealed interface MigrationListDialog {

    data class Migrate(val copy: Boolean, val total: Int, val skipped: Int) : MigrationListDialog

    data class Progress(val progress: Float) : MigrationListDialog

    data object Exit : MigrationListDialog
}

data class MigrationListUiState(
    val isLoading: Boolean = true,
    val items: List<MigratingNovel> = emptyList(),
    val dialog: MigrationListDialog? = null,
    val finished: Boolean = false,
    val error: UiText? = null,
) {
    val finishedCount: Int get() = items.count { it.result != MatchResult.Searching }

    /** Mihon's « complete »: every search ended, and one found a match at least. */
    val migrationComplete: Boolean
        get() = items.none { it.result == MatchResult.Searching } && items.any { it.result is MatchResult.Found }
}
