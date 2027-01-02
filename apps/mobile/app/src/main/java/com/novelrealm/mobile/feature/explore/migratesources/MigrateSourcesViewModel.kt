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
// MigrateSourceViewModel.kt.
// Modified for Novel Realm: the sources of the phone's library through GetSourcesWithFavoriteCount, named by their row
// and drawn with the logo of the index; the toggles of the sort as actions.
package com.novelrealm.mobile.feature.explore.migratesources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.migration.settings.MigrationSortDirection
import com.novelrealm.mobile.core.data.migration.settings.MigrationSortMode
import com.novelrealm.mobile.core.data.source.registry.SourceRegistry
import com.novelrealm.mobile.core.data.source.siteicon.SiteIcon
import com.novelrealm.mobile.core.data.sourcedb.GetSourcesWithFavoriteCount
import com.novelrealm.mobile.core.data.sourcedb.SetMigrateSorting
import com.novelrealm.mobile.core.data.sourcedb.StoredSource
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Mihon's Migrate tab: the sources of the library with the count of their novels, in the order the member chose. */
class MigrateSourcesViewModel(
    getSourcesWithFavoriteCount: GetSourcesWithFavoriteCount,
    private val setMigrateSorting: SetMigrateSorting,
    private val preferences: SourcePreferences,
    registry: SourceRegistry,
) : ViewModel() {

    val uiState: StateFlow<MigrateSourcesUiState> = combine(getSourcesWithFavoriteCount.subscribe(),
        registry.logos, preferences.migrationSortingMode.changes(),
        preferences.migrationSortingDirection.changes()) { sources, logos, mode, direction ->
        MigrateSourcesUiState(isLoading = false, items = sources.map { it.toLibrarySource(logos) },
            sortMode = mode, sortDirection = direction)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, MigrateSourcesUiState())

    fun onAction(action: MigrateSourcesAction) {
        val mode = preferences.migrationSortingMode.get()
        val direction = preferences.migrationSortingDirection.get()

        when (action) {
            // The list follows the database: nothing to read again
            MigrateSourcesAction.Refresh -> Unit
            MigrateSourcesAction.ToggleSortMode -> setMigrateSorting.await(
                if (mode == MigrationSortMode.Alphabetical) MigrationSortMode.Total else MigrationSortMode.Alphabetical,
                direction)
            MigrateSourcesAction.ToggleSortDirection -> setMigrateSorting.await(mode,
                if (direction == MigrationSortDirection.Ascending) MigrationSortDirection.Descending
                else MigrationSortDirection.Ascending)
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                MigrateSourcesViewModel(container.interactors.getSourcesWithFavoriteCount,
                    container.interactors.setMigrateSorting, container.sourcePreferences, container.sourceRegistry)
            }
        }
    }
}

private fun Pair<StoredSource, Long>.toLibrarySource(icons: Map<String, SiteIcon>): LibrarySource {
    val (source, count) = this

    return LibrarySource(source.key.ifEmpty { source.name }, source.name.ifBlank { source.key }, source.language,
        source.installed, count.toInt(), icons[source.key])
}
