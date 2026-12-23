// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, domain/src/main/java/tachiyomi/domain/category/model/Category.kt and
// NewCategory.kt.
// Modified for Novel Realm: the uuid that names a category on every device, and in the settings; no Java serialization;
// the rule of the included and excluded categories, which Mihon writes in each of its readers, in one place.
package com.novelrealm.mobile.core.data.category

import com.novelrealm.mobile.core.database.GetCategoriesByNovelIds
import com.novelrealm.mobile.core.database.Category as CategoryRow

data class Category(val id: Long, val uuid: String, val name: String, val order: Long, val flags: Long) {

    val isSystemCategory: Boolean = id == UNCATEGORIZED_ID

    /** The key the settings name this category by: its uuid, and "0" for the default one. */
    val settingKey: String get() = if (isSystemCategory) UNCATEGORIZED_ID.toString() else uuid

    companion object {
        const val UNCATEGORIZED_ID = 0L
    }
}

/** A category to create, under a fresh uuid unless it names its own, as the debug seed's shelves do. */
data class NewCategory(val name: String, val flags: Long, val uuid: String? = null)

internal fun CategoryRow.toCategory(): Category = Category(id, uuid, name, order, flags)

internal fun GetCategoriesByNovelIds.toCategory(): Category = Category(id, uuid, name, order, flags)

/** The categories a list keeps: in one of [included] when it names any, and in none of [excluded]. */
data class CategoryFilter(val included: Set<Long> = emptySet(), val excluded: Set<Long> = emptySet()) {

    val isActive: Boolean get() = included.isNotEmpty() || excluded.isNotEmpty()

    /** Whether a novel of the categories [ids] is kept; a novel of none is in the default one. */
    fun accepts(ids: Collection<Long>): Boolean {
        val own = ids.ifEmpty { listOf(Category.UNCATEGORIZED_ID) }

        return (included.isEmpty() || own.any { it in included }) && own.none { it in excluded }
    }
}

/**
 * The filter a setting asks for among these categories, those of the open account. The settings are the phone's: a key
 * that names none of these, of a category deleted since or of another account, counts as never chosen.
 */
fun List<Category>.filterOf(included: Set<String>, excluded: Set<String>): CategoryFilter =
    CategoryFilter(idsOf(included), idsOf(excluded))

private fun List<Category>.idsOf(keys: Set<String>): Set<Long> =
    filter { it.settingKey in keys }.mapTo(HashSet()) { it.id }
