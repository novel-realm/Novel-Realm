// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, data/src/main/java/tachiyomi/data/updates/UpdatesRepositoryImpl.kt.
// Modified for Novel Realm: manga renamed novel; no scanlator filter; the filters in one UpdatesFilter, categories
// included; the queries run through the profile's DatabaseHandler.
package com.novelrealm.mobile.core.data.updates

import app.cash.sqldelight.async.coroutines.awaitAsList
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class UpdatesRepository(private val handler: DatabaseHandler) {

    suspend fun awaitWithRead(read: Boolean, after: Instant, limit: Long): List<UpdatesWithRelations> = handler.await {
        updatesViewQueries.getUpdatesByReadStatus(read, after, limit, ::UpdatesRow).awaitAsList()
            .map { it.toUpdatesWithRelations() }
    }

    fun subscribeAll(after: Instant, limit: Long, filter: UpdatesFilter): Flow<List<UpdatesWithRelations>> =
        handler.subscribeToList {
            updatesViewQueries.getRecentUpdatesWithFilters(
                after = after,
                read = filter.read,
                started = filter.started?.let { if (it) 1L else 0L },
                bookmarked = filter.bookmarked,
                includedEmpty = filter.categories.included.isEmpty(),
                includedCategories = filter.categories.included,
                excludedEmpty = filter.categories.excluded.isEmpty(),
                excludedCategories = filter.categories.excluded,
                limit = limit,
                mapper = ::UpdatesRow,
            )
        }.map { rows -> rows.map { it.toUpdatesWithRelations() } }

    fun subscribeWithRead(read: Boolean, after: Instant, limit: Long): Flow<List<UpdatesWithRelations>> =
        handler.subscribeToList { updatesViewQueries.getUpdatesByReadStatus(read, after, limit, ::UpdatesRow) }
            .map { rows -> rows.map { it.toUpdatesWithRelations() } }
}
