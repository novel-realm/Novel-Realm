// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/browse/migration/sources/
// MigrateSourceViewModel.kt (State) and app/src/main/java/eu/kanade/domain/source/interactor/
// GetSourcesWithFavoriteCount.kt (sortFn).
// Modified for Novel Realm: a source of the library is the site of the edition a novel is followed through, known by
// its key, and it is not installed when the index of the extensions no longer lists it, added by the member or not.
package com.novelrealm.mobile.feature.explore.migratesources

import com.novelrealm.mobile.core.data.migration.settings.MigrationSortDirection
import com.novelrealm.mobile.core.data.migration.settings.MigrationSortMode
import com.novelrealm.mobile.core.data.source.index.ExtensionIcon
import com.novelrealm.mobile.core.designsystem.text.UiText

/** A source the library follows novels through, with the count of those novels and the logo of its site. */
data class LibrarySource(
    val siteKey: String,
    val name: String,
    val language: String,
    val installed: Boolean,
    val count: Int,
    val icon: ExtensionIcon? = null,
)

data class MigrateSourcesUiState(
    val isLoading: Boolean = true,
    val items: List<LibrarySource> = emptyList(),
    val sortMode: MigrationSortMode = MigrationSortMode.Alphabetical,
    val sortDirection: MigrationSortDirection = MigrationSortDirection.Ascending,
    val error: UiText? = null,
) {
    val isEmpty: Boolean get() = items.isEmpty()
}

/**
 * Mihon's order of the sources: those not installed first, then by name or by count, the whole order reversed when
 * descending.
 */
internal fun List<LibrarySource>.sortedFor(mode: MigrationSortMode, direction: MigrationSortDirection):
    List<LibrarySource> {
    val byMode = when (mode) {
        MigrationSortMode.Alphabetical -> compareBy<LibrarySource> { it.installed }.thenBy { it.name.lowercase() }
        MigrationSortMode.Total -> compareBy<LibrarySource> { it.installed }.thenBy { it.count }
    }

    return sortedWith(if (direction == MigrationSortDirection.Ascending) byMode else byMode.reversed())
}
