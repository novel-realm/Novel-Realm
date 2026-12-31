// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, domain/src/main/java/tachiyomi/domain/source/interactor/
// GetSourcesWithNonLibraryManga.kt.
// Modified for Novel Realm: manga renamed novel; the sources are the rows of the phone's database, sorted by name.
package com.novelrealm.mobile.core.data.sourcedb

import com.novelrealm.mobile.core.data.novel.LibraryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A source and the number of its deletable novels. */
data class SourceWithCount(val source: StoredSource, val count: Long) {
    val id: Long get() = source.id
}

/** The sources that have novels outside the library, which the database clean-up offers to delete. */
class GetSourcesWithNonLibraryNovel(
    private val libraryRepository: LibraryRepository,
    private val sourceRepository: SourceRepository,
) {

    fun subscribe(keepRead: Boolean): Flow<List<SourceWithCount>> =
        libraryRepository.subscribeSourceIdWithNonLibraryCount(keepRead).map { counts ->
            val sources = sourceRepository.getAll().associateBy { it.id }

            counts.map { (id, count) ->
                SourceWithCount(sources[id] ?: StoredSource(id, "", "", id.toString(), "", installed = false), count)
            }.sortedBy { it.source.name.lowercase() }
        }

    suspend fun delete(sourceIds: List<Long>, keepRead: Boolean) =
        libraryRepository.deleteNonLibraryNovel(sourceIds, keepRead)
}
