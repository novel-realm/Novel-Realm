// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/domain/source/interactor/
// GetSourcesWithFavoriteCount.kt and SetMigrateSorting.kt.
// Modified for Novel Realm: both interactors use the sources stored on the phone. A missing source keeps its last
// known name. Only a source the phone has never seen uses its id as a name.
package com.novelrealm.mobile.core.data.sourcedb

import com.novelrealm.mobile.core.data.migration.settings.MigrationSortDirection
import com.novelrealm.mobile.core.data.migration.settings.MigrationSortMode
import com.novelrealm.mobile.core.data.novel.LibraryRepository
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class GetSourcesWithFavoriteCount(
    private val libraryRepository: LibraryRepository,
    private val sourceRepository: SourceRepository,
    private val preferences: SourcePreferences,
) {

    fun subscribe(): Flow<List<Pair<StoredSource, Long>>> = combine(
        preferences.migrationSortingDirection.changes(),
        preferences.migrationSortingMode.changes(),
        libraryRepository.subscribeSourceIdWithFavoriteCount(),
    ) { direction, mode, counts ->
        val sources = sourceRepository.getAll().associateBy { it.id }

        counts.map { (id, count) -> (sources[id] ?: unknownSource(id)) to count }.sortedWith(sortFn(direction, mode))
    }

    private fun sortFn(direction: MigrationSortDirection, mode: MigrationSortMode):
        Comparator<Pair<StoredSource, Long>> {
        val stubsFirst = compareBy<Pair<StoredSource, Long>> { it.first.installed }
        val sorted = when (mode) {
            MigrationSortMode.Alphabetical -> stubsFirst.thenComparing({ it.first.name.lowercase() }, collator)
            MigrationSortMode.Total -> stubsFirst.thenBy { it.second }
        }

        return if (direction == MigrationSortDirection.Ascending) sorted else sorted.reversed()
    }

    private fun unknownSource(id: Long) = StoredSource(id, "", "", id.toString(), "", installed = false)

    private companion object {
        val collator: Collator = Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY }
    }
}

class SetMigrateSorting(private val preferences: SourcePreferences) {

    fun await(mode: MigrationSortMode, direction: MigrationSortDirection) {
        preferences.migrationSortingMode.set(mode)
        preferences.migrationSortingDirection.set(direction)
    }
}
