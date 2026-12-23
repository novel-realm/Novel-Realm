// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/mihon/feature/migration/dialog/MigrateMangaDialog.kt
// (MigrateDialogViewModel.State).
// Modified for Novel Realm: the novels stay in the view model, and the state says why a move failed.
package com.novelrealm.mobile.feature.explore.migratedialog

import com.novelrealm.mobile.core.data.migration.settings.MigrationFlag
import com.novelrealm.mobile.core.designsystem.text.UiText

/** The data the novel has to carry, those the member chose, and how the move goes. */
data class MigrateDialogUiState(
    val applicableFlags: List<MigrationFlag> = emptyList(),
    val selectedFlags: Set<MigrationFlag> = emptySet(),
    val isMigrating: Boolean = false,
    val isMigrated: Boolean = false,
    val error: UiText? = null,
)
